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

            // 动态注册并开始定时刷新网关在协调中心处的活跃租约 (25s 心跳频率)
            startRegistryRenew(port);
            startHttpKickEndpoint();

            // 4. 注册优雅关闭的 JVM 钩子，确保突然退出时网络资源正常回收
            Runtime.getRuntime().addShutdownHook(new Thread(this::shutdown));

            // 5. 监听通道关闭事件（同步阻塞，直到服务端关闭）
            future.channel().closeFuture().sync();
        } finally {
            shutdown();
        }
    }

    /**
     * 优雅停机，释放所有 EventLoopGroup 的系统资源
     */
    public void shutdown() {
        // 关闭注册续租调度器
        try {
            registryScheduler.shutdownNow();
        } catch (Exception e) {}

        // 主动注销节点
        unregisterFromCoordinator(port);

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

    private static final java.net.http.HttpClient REG_CLIENT = java.net.http.HttpClient.newHttpClient();
    
    private final java.util.concurrent.ScheduledExecutorService registryScheduler = 
            java.util.concurrent.Executors.newSingleThreadScheduledExecutor(r -> {
                Thread thread = new Thread(r, "gateway-registry-renew");
                thread.setDaemon(true);
                return thread;
            });

    private void startRegistryRenew(int port) {
        registryScheduler.scheduleAtFixedRate(() -> {
            try {
                java.net.http.HttpRequest request = java.net.http.HttpRequest.newBuilder()
                        .uri(java.net.URI.create("http://localhost:8081/api/business/gateway/register?ip=127.0.0.1&port=" + port))
                        .POST(java.net.http.HttpRequest.BodyPublishers.noBody())
                        .build();
                REG_CLIENT.sendAsync(request, java.net.http.HttpResponse.BodyHandlers.ofString())
                        .thenAccept(res -> log.debug("[Registry] Renewed lease with coordinator on port: {}", port))
                        .exceptionally(ex -> {
                            log.debug("[Registry] Coordinator offline, lease renewal skipped.");
                            return null;
                        });
            } catch (Exception e) {
                log.error("Failed to renew gateway registry lease", e);
            }
        }, 0, 25, java.util.concurrent.TimeUnit.SECONDS);
    }

    private void unregisterFromCoordinator(int port) {
        try {
            java.net.http.HttpRequest request = java.net.http.HttpRequest.newBuilder()
                    .uri(java.net.URI.create("http://localhost:8081/api/business/gateway/unregister?ip=127.0.0.1&port=" + port))
                    .POST(java.net.http.HttpRequest.BodyPublishers.noBody())
                    .build();
            // 同步发送，确保进程终止前完成注销
            REG_CLIENT.send(request, java.net.http.HttpResponse.BodyHandlers.ofString());
            log.info("[Registry] Successfully unregistered gateway from coordinator.");
        } catch (Exception e) {
            log.warn("[Registry] Failed to unregister gateway (Coordinator offline)");
        }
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
        int port = 8080;
        new ImGatewayServer(port).start();
    }
}
