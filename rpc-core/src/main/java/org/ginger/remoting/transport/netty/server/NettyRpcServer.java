package org.ginger.remoting.transport.netty.server;

import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.logging.LogLevel;
import io.netty.handler.logging.LoggingHandler;
import io.netty.handler.timeout.IdleStateHandler;
import org.ginger.codec.RpcMessageDecoder;
import org.ginger.codec.RpcMessageEncoder;
import org.ginger.handler.NettyServerHeartbeatHandler;
import org.ginger.factory.SingletonFactory;
import org.ginger.provider.ServiceProvider;
import org.ginger.provider.impl.ServiceProviderImpl;
import org.ginger.registry.ServiceRegistry;
import org.ginger.registry.zk.ZkServiceRegistryImpl;
import org.ginger.registry.zk.util.CuratorUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.InetSocketAddress;
import java.util.concurrent.TimeUnit;

/**
 * Netty 服务端通信引导类
 *
 * @author ginger
 */
public class NettyRpcServer {
    private static final Logger log = LoggerFactory.getLogger(NettyRpcServer.class);

    private final EventLoopGroup bossGroup;
    private final EventLoopGroup workerGroup;
    private Channel channel;
    
    private final String host;
    private final ServiceProvider serviceProvider;
    private final ServiceRegistry serviceRegistry;

    public NettyRpcServer() {
        this("127.0.0.1");
    }

    public NettyRpcServer(String host) {
        this.host = host;
        this.bossGroup = new NioEventLoopGroup(1);
        this.workerGroup = new NioEventLoopGroup();
        this.serviceProvider = SingletonFactory.getSingleton(ServiceProviderImpl.class);
        this.serviceRegistry = SingletonFactory.getSingleton(ZkServiceRegistryImpl.class);
    }

    /**
     * 注册服务（包含本地内存容器注册和远程注册中心注册）
     *
     * @param service          具体服务的实例对象
     * @param serviceInterface 该服务实现的接口类 Class 对象
     * @param port             服务端监听端口
     */
    public void registerService(Object service, Class<?> serviceInterface, int port) {
        // 1. 发布到本地服务注册管理器中
        serviceProvider.publishService(service, serviceInterface);
        // 2. 注册到远程 ZooKeeper 注册中心
        serviceRegistry.registerService(serviceInterface.getName(), new InetSocketAddress(host, port));
        // 3. 注册 JVM 关闭钩子，以便在系统退出时优雅销毁临时节点
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            CuratorUtils.clearRegistry(CuratorUtils.getZkClient(), new InetSocketAddress(host, port));
        }));
    }

    /**
     * 启动服务端并监听指定端口
     *
     * @param port 监听的端口
     */
    public void start(int port) {
        try {
            ServerBootstrap b = new ServerBootstrap();
            b.group(bossGroup, workerGroup)
                    .channel(NioServerSocketChannel.class)
                    // TCP 半连接队列大小
                    .option(ChannelOption.SO_BACKLOG, 128)
                    // 开启 TCP 底层心跳机制
                    .childOption(ChannelOption.SO_KEEPALIVE, true)
                    // 禁用 Nagle 算法，尽早发送数据（提高响应度）
                    .childOption(ChannelOption.TCP_NODELAY, true)
                    .handler(new LoggingHandler(LogLevel.INFO))
                    .childHandler(new ChannelInitializer<SocketChannel>() {
                        @Override
                        protected void initChannel(SocketChannel ch) {
                            ChannelPipeline pipeline = ch.pipeline();
                            // 30秒内服务端若没有读到客户端的任何数据，则触发 READER_IDLE 读空闲事件，主动剔除连接
                            pipeline.addLast(new IdleStateHandler(30, 0, 0, TimeUnit.SECONDS));
                            pipeline.addLast(new RpcMessageDecoder());
                            pipeline.addLast(new RpcMessageEncoder());
                            // 注册服务端心跳响应处理器
                            pipeline.addLast(new NettyServerHeartbeatHandler());
                            pipeline.addLast(new NettyRpcServerHandler());
                        }
                    });

            // 绑定端口并同步等待成功
            ChannelFuture channelFuture = b.bind(port).sync();
            this.channel = channelFuture.channel();
            log.info("NettyRpcServer started on port: {}", port);
        } catch (InterruptedException e) {
            log.error("Start server got interrupted exception", e);
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.error("Start server failed!", e);
            throw new RuntimeException("Start NettyRpcServer failed", e);
        }
    }

    /**
     * 关闭服务端 EventLoop 释放资源
     */
    public void close() {
        log.info("Shutdown NettyRpcServer...");
        if (channel != null) {
            channel.close();
        }
        bossGroup.shutdownGracefully();
        workerGroup.shutdownGracefully();
    }
}
