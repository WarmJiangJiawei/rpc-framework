package org.ginger.im.server;

import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.logging.LogLevel;
import io.netty.handler.logging.LoggingHandler;
import org.ginger.im.common.codec.IMPacketDecoder;
import org.ginger.im.common.codec.IMPacketEncoder;
import org.ginger.im.api.rpc.IMServerRpcService;
import org.ginger.im.server.disruptor.DisruptorQueue;
import org.ginger.im.server.handler.IMNettyServerHandler;
import org.ginger.im.server.rpc.IMServerRpcServiceImpl;
import org.ginger.im.server.session.RedisSessionRouter;
import org.ginger.remoting.transport.netty.server.NettyRpcServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * IM 网关节点启动入口类
 * 同时启动：1. 用于客户端连接的长连接 Netty 服务端；2. 用于服务器间跨机路由转发的 Netty RPC 服务端。
 *
 * @author ginger
 */
public class IMServerApp {
    private static final Logger log = LoggerFactory.getLogger(IMServerApp.class);

    private final String host;
    private final int imPort;
    private final int rpcPort;
    private final int wsPort;

    private EventLoopGroup bossGroup;
    private EventLoopGroup workerGroup;
    private Channel imChannel;
    private NettyRpcServer rpcServer;
    private DisruptorQueue disruptorQueue;

    private EventLoopGroup wsBossGroup;
    private EventLoopGroup wsWorkerGroup;
    private Channel wsChannel;

    public IMServerApp(String host, int imPort, int rpcPort) {
        this(host, imPort, rpcPort, imPort + 2); // 默认偏移 2 (例如 9001 -> 9003)
    }

    public IMServerApp(String host, int imPort, int rpcPort, int wsPort) {
        this.host = host;
        this.imPort = imPort;
        this.rpcPort = rpcPort;
        this.wsPort = wsPort;
    }

    /**
     * 启动当前 IM 网关节点
     *
     * @param redisHost Redis 服务器地址
     * @param redisPort Redis 服务器端口
     */
    public void start(String redisHost, int redisPort) {
        try {
            // 1. 初始化 Redis 路由管理器
            RedisSessionRouter.init(redisHost, redisPort);

            // 2. 初始化 Disruptor 无锁队列，配置 1024 缓冲区与 4 个工作线程进行分流消费
            String rpcAddress = host + ":" + rpcPort;
            this.disruptorQueue = new DisruptorQueue(rpcAddress, 1024, 4);

            // 3. 启动 RPC 服务端，发布 IMServerRpcService 实例，用于集群节点间的消息相互路由转发
            this.rpcServer = new NettyRpcServer(host);
            rpcServer.registerService(new IMServerRpcServiceImpl(), IMServerRpcService.class, rpcPort);
            
            // RPC 服务端监听需要开辟独立线程启动，防止阻塞主线程
            new Thread(() -> rpcServer.start(rpcPort), "im-rpc-server-thread").start();
            log.info("RPC services registered. Server address published as: [{}]", rpcAddress);

            // 4. 启动主长连接服务监听 (Netty TCP Server)
            this.bossGroup = new NioEventLoopGroup(1);
            this.workerGroup = new NioEventLoopGroup();

            ServerBootstrap b = new ServerBootstrap();
            b.group(bossGroup, workerGroup)
                    .channel(NioServerSocketChannel.class)
                    .option(ChannelOption.SO_BACKLOG, 128)
                    .childOption(ChannelOption.SO_KEEPALIVE, true)
                    .childOption(ChannelOption.TCP_NODELAY, true)
                    .handler(new LoggingHandler(LogLevel.INFO))
                    .childHandler(new ChannelInitializer<SocketChannel>() {
                        @Override
                        protected void initChannel(SocketChannel ch) {
                            ChannelPipeline pipeline = ch.pipeline();
                            pipeline.addLast(new IMPacketDecoder());
                            pipeline.addLast(new IMPacketEncoder());
                            pipeline.addLast(new IMNettyServerHandler(disruptorQueue));
                        }
                    });

            ChannelFuture future = b.bind(imPort).sync();
            this.imChannel = future.channel();
            log.info("IM Netty Server started successfully, listening on port: [{}]", imPort);

            // 5. 启动 Netty WebSocket 服务端 (用于网页端 Vue 3 长连接)
            this.wsBossGroup = new NioEventLoopGroup(1);
            this.wsWorkerGroup = new NioEventLoopGroup();
            org.ginger.im.common.codec.WebSocketPacketCodec wsPacketCodec = new org.ginger.im.common.codec.WebSocketPacketCodec();

            ServerBootstrap wsBootstrap = new ServerBootstrap();
            wsBootstrap.group(wsBossGroup, wsWorkerGroup)
                    .channel(NioServerSocketChannel.class)
                    .option(ChannelOption.SO_BACKLOG, 128)
                    .childOption(ChannelOption.SO_KEEPALIVE, true)
                    .childOption(ChannelOption.TCP_NODELAY, true)
                    .childHandler(new ChannelInitializer<SocketChannel>() {
                        @Override
                        protected void initChannel(SocketChannel ch) {
                            ChannelPipeline pipeline = ch.pipeline();
                            pipeline.addLast(new io.netty.handler.codec.http.HttpServerCodec());
                            pipeline.addLast(new io.netty.handler.codec.http.HttpObjectAggregator(65536));
                            pipeline.addLast(new io.netty.handler.codec.http.websocketx.WebSocketServerProtocolHandler("/ws"));
                            pipeline.addLast(wsPacketCodec); // sharable
                            pipeline.addLast(new IMNettyServerHandler(disruptorQueue));
                        }
                    });

            ChannelFuture wsFuture = wsBootstrap.bind(wsPort).sync();
            this.wsChannel = wsFuture.channel();
            log.info("IM WebSocket Server started successfully, listening on port: [{}]", wsPort);

        } catch (Exception e) {
            log.error("Failed to start IM Gateway Node!", e);
            stop();
            throw new RuntimeException("IMServer start failed", e);
        }
    }

    /**
     * 优雅关闭节点释放网络、线程资源
     */
    public void stop() {
        log.info("Stopping IM Gateway Node...");
        if (imChannel != null) {
            imChannel.close();
        }
        if (wsChannel != null) {
            wsChannel.close();
        }
        if (bossGroup != null) {
            bossGroup.shutdownGracefully();
        }
        if (workerGroup != null) {
            workerGroup.shutdownGracefully();
        }
        if (wsBossGroup != null) {
            wsBossGroup.shutdownGracefully();
        }
        if (wsWorkerGroup != null) {
            wsWorkerGroup.shutdownGracefully();
        }
        if (rpcServer != null) {
            rpcServer.close();
        }
        if (disruptorQueue != null) {
            disruptorQueue.shutdown();
        }
        log.info("IM Gateway Node stopped completely.");
    }

    public static void main(String[] args) {
        String host = "127.0.0.1";
        int imPort = 9001;
        int rpcPort = 8001;
        int wsPort = imPort + 2;

        if (args.length >= 3) {
            host = args[0];
            imPort = Integer.parseInt(args[1]);
            rpcPort = Integer.parseInt(args[2]);
            wsPort = imPort + 2;
        }
        if (args.length >= 4) {
            wsPort = Integer.parseInt(args[3]);
        }

        IMServerApp app = new IMServerApp(host, imPort, rpcPort, wsPort);
        app.start("127.0.0.1", 6379);

        // 注册 JVM 优雅关闭钩子
        Runtime.getRuntime().addShutdownHook(new Thread(app::stop));

        // 挂起主线程
        try {
            Thread.currentThread().join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
