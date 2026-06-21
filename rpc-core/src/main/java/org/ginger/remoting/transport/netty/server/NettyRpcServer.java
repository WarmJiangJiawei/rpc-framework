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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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

    public NettyRpcServer() {
        this.bossGroup = new NioEventLoopGroup(1);
        this.workerGroup = new NioEventLoopGroup();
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
