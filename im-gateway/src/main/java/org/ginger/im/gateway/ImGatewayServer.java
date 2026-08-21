package org.ginger.im.gateway;

import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import lombok.extern.slf4j.Slf4j;
import org.ginger.im.gateway.handler.ImChannelInitializer;

/**
 * Netty WebSocket 接入网关主启动引导类
 * 负责端口绑定、I/O 线程模型配置及生命周期管理
 *
 * @author ginger
 */
@Slf4j
public class ImGatewayServer {

    private final int port;
    private EventLoopGroup bossGroup;
    private EventLoopGroup workerGroup;

    public ImGatewayServer(int port) {
        this.port = port;
    }

    /**
     * 启动 Netty WebSocket 服务端
     */
    public void start() throws Exception {
        // 0. 初始化 Disruptor 队列管理器与 Redis 路由管理器
        org.ginger.im.gateway.disruptor.DisruptorManager.init();
        org.ginger.im.gateway.route.RedisRouteManager.getInstance().init();

        // 1. 创建 Boss 线程池：负责接收客户端连接请求 (通常 1 个线程足够)
        bossGroup = new NioEventLoopGroup(1);
        // 2. 创建 Worker 线程池：负责处理连接的读写事件，默认线程数为 CPU 核心数 * 2
        workerGroup = new NioEventLoopGroup();

        try {
            ServerBootstrap bootstrap = new ServerBootstrap();
            bootstrap.group(bossGroup, workerGroup)
                    .channel(NioServerSocketChannel.class) // 指定 NIO 传输通道类型
                    .option(ChannelOption.SO_BACKLOG, 1024) // 暂存已完成三次握手的请求队列大小
                    .childOption(ChannelOption.SO_KEEPALIVE, true) // 开启 TCP 心跳探测
                    .childHandler(new ImChannelInitializer()); // 装配管道链

            // 3. 绑定端口并同步等待成功，获取服务通道
            ChannelFuture future = bootstrap.bind(port).sync();
            log.info("IM Gateway Server successfully bound and listening on port: {}", port);

            // 动态注册至 Nacos 注册中心 (127.0.0.1:8848)
            registerToNacos(port);
            startHttpKickEndpoint();

            // 4. 注册优雅关闭的 JVM 钩子，确保突然退出时网络资源正常回收
            Runtime.getRuntime().addShutdownHook(new Thread(this::shutdown));

            // 5. 监听通道关闭事件（同步阻塞，直到服务端关闭）
            future.channel().closeFuture().sync();
        } finally {
            shutdown();
        }
    }

    private com.alibaba.nacos.api.naming.NamingService namingService;

    private void registerToNacos(int port) {
        try {
            String nacosServerAddr = System.getProperty("nacos.server-addr", System.getenv("NACOS_SERVER_ADDR"));
            if (nacosServerAddr == null || nacosServerAddr.trim().isEmpty()) {
                nacosServerAddr = readNacosServerAddrFromYml();
            }
            if (nacosServerAddr == null || nacosServerAddr.trim().isEmpty()) {
                nacosServerAddr = "127.0.0.1:8848";
            }
            log.info("[NacosRegistry] Registering Netty Gateway node (port {}) to Nacos at {} ...", port, nacosServerAddr);
            namingService = com.alibaba.nacos.api.naming.NamingFactory.createNamingService(nacosServerAddr);
            namingService.registerInstance("im-gateway", "127.0.0.1", port);
            log.info("[NacosRegistry] Successfully registered 'im-gateway' instance (127.0.0.1:{}) to Nacos Registry Center!", port);
        } catch (Exception e) {
            log.warn("[NacosRegistry] Failed to register to Nacos (Nacos Server offline): {}. Running standalone.", e.getMessage());
        }
    }

    private String readNacosServerAddrFromYml() {
        try (java.io.InputStream in = ImGatewayServer.class.getResourceAsStream("/application.yml")) {
            if (in != null) {
                java.io.BufferedReader reader = new java.io.BufferedReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
                String line;
                while ((line = reader.readLine()) != null) {
                    line = line.trim();
                    if (line.startsWith("server-addr:")) {
                        String raw = line.substring("server-addr:".length()).trim();
                        if (raw.startsWith("${") && raw.endsWith("}")) {
                            String inner = raw.substring(2, raw.length() - 1);
                            if (inner.contains(":")) {
                                return inner.split(":", 2)[1].trim();
                            }
                        }
                        return raw;
                    }
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    private void unregisterFromNacos(int port) {
        if (namingService != null) {
            try {
                namingService.deregisterInstance("im-gateway", "127.0.0.1", port);
                log.info("[NacosRegistry] Successfully deregistered 'im-gateway' instance (127.0.0.1:{}) from Nacos.", port);
            } catch (Exception e) {
                log.warn("[NacosRegistry] Failed to deregister from Nacos: {}", e.getMessage());
            }
        }
    }

    /**
     * 优雅停机，释放所有 EventLoopGroup 的系统资源与 Nacos 租约
     */
    public void shutdown() {
        // 主动从 Nacos 注册中心注销节点
        unregisterFromNacos(port);

        if (bossGroup != null && !bossGroup.isShuttingDown()) {
            bossGroup.shutdownGracefully();
            log.info("Netty BossGroup has been shut down gracefully.");
        }
        if (workerGroup != null && !workerGroup.isShuttingDown()) {
            workerGroup.shutdownGracefully();
            log.info("Netty WorkerGroup has been shut down gracefully.");
        }
        org.ginger.im.gateway.disruptor.DisruptorManager.shutdown();
        org.ginger.im.gateway.route.RedisRouteManager.getInstance().shutdown();
        org.ginger.im.gateway.session.UnackedMessageManager.getInstance().shutdown();
    }

    private void startHttpKickEndpoint() {
        try {
            com.sun.net.httpserver.HttpServer kickServer = com.sun.net.httpserver.HttpServer.create(
                    new java.net.InetSocketAddress(52026), 0);
            kickServer.createContext("/kick", exchange -> {
                try {
                    String query = exchange.getRequestURI().getQuery();
                    String userId = "";
                    String reason = "违反企业安全合规协议，强制下线";
                    if (query != null) {
                        for (String param : query.split("&")) {
                            String[] pair = param.split("=");
                            if (pair.length == 2) {
                                if ("userId".equals(pair[0])) userId = java.net.URLDecoder.decode(pair[1], java.nio.charset.StandardCharsets.UTF_8);
                                if ("reason".equals(pair[0])) reason = java.net.URLDecoder.decode(pair[1], java.nio.charset.StandardCharsets.UTF_8);
                            }
                        }
                    }
                    if (!userId.isEmpty()) {
                        org.ginger.im.gateway.session.LocalSessionManager.getInstance().kickUserLocally(userId, reason);
                        log.warn("[HttpKickEndpoint] Received direct HTTP kickout request for user: {}, reason: {}", userId, reason);
                    }
                    byte[] resp = "{\"success\":true,\"message\":\"User kicked\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().set("Content-Type", "application/json");
                    exchange.sendResponseHeaders(200, resp.length);
                    exchange.getResponseBody().write(resp);
                    exchange.close();
                } catch (Exception e) {
                    log.error("Http kick error", e);
                }
            });
            kickServer.start();
            log.info("IM Gateway Direct HTTP Kick Endpoint listening on port: 52026");
        } catch (Exception e) {
            log.warn("Failed to start HTTP kick endpoint: {}", e.getMessage());
        }
    }

    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(System.getProperty("im.gateway.port", "52025"));
        new ImGatewayServer(port).start();
    }
}
