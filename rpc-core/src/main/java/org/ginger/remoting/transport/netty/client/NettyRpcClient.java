package org.ginger.remoting.transport.netty.client;

import io.netty.bootstrap.Bootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.timeout.IdleStateHandler;
import org.ginger.codec.RpcMessageDecoder;
import org.ginger.codec.RpcMessageEncoder;
import org.ginger.factory.SingletonFactory;
import org.ginger.handler.NettyClientHeartbeatHandler;
import org.ginger.message.RpcMessage;
import org.ginger.message.RpcResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.InetSocketAddress;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Netty 客户端通信引导类
 *
 * @author ginger
 */
public class NettyRpcClient {
    private static final Logger log = LoggerFactory.getLogger(NettyRpcClient.class);

    private final Bootstrap bootstrap;
    private final EventLoopGroup eventLoopGroup;
    private final UnprocessedRequests unprocessedRequests;
    
    /**
     * 缓存已连接成功的 Channel，避免每次发送请求都重复创建物理连接
     * Key: 服务端地址, Value: Channel
     */
    private final Map<String, Channel> channelMap = new ConcurrentHashMap<>();

    public NettyRpcClient() {
        this.eventLoopGroup = new NioEventLoopGroup();
        this.bootstrap = new Bootstrap();
        this.unprocessedRequests = SingletonFactory.getSingleton(UnprocessedRequests.class);
        
        bootstrap.group(eventLoopGroup)
                .channel(NioSocketChannel.class)
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 5000)
                .handler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) {
                        ChannelPipeline pipeline = ch.pipeline();
                        // 15秒内没有写数据出站，则触发 WRITER_IDLE 事件，客户端自动发出心跳包 PING
                        pipeline.addLast(new IdleStateHandler(0, 15, 0, TimeUnit.SECONDS));
                        pipeline.addLast(new RpcMessageDecoder());
                        pipeline.addLast(new RpcMessageEncoder());
                        // 注册客户端心跳处理器 (默认序列化使用 Kryo: 2)
                        pipeline.addLast(new NettyClientHeartbeatHandler((byte) 2));
                        pipeline.addLast(new NettyRpcClientHandler());
                    }
                });
    }

    /**
     * 发送异步请求
     *
     * @param rpcMessage 请求数据帧
     * @param inetSocketAddress 服务端地址
     * @return 用于异步等待响应的 CompletableFuture
     */
    public CompletableFuture<RpcResponse> sendRequest(RpcMessage rpcMessage, InetSocketAddress inetSocketAddress) {
        CompletableFuture<RpcResponse> resultFuture = new CompletableFuture<>();
        try {
            Channel channel = getChannel(inetSocketAddress);
            if (channel.isActive()) {
                // 将结果 Future 登记到等待容器中
                unprocessedRequests.put(rpcMessage.getHeader().getRequestId() + "", resultFuture);
                channel.writeAndFlush(rpcMessage).addListener((ChannelFutureListener) future -> {
                    if (future.isSuccess()) {
                        log.debug("Client successfully sent message: {}", rpcMessage);
                        if (rpcMessage.getBody() instanceof org.ginger.message.RpcRequest) {
                            org.ginger.message.RpcRequest req = (org.ginger.message.RpcRequest) rpcMessage.getBody();
                            log.info("\n" +
                                    "┌──────────────────────────────────────────────────────────┐\n" +
                                    "│  [RPC REQUEST SENT]                                      │\n" +
                                    "├──────────────────────────────────────────────────────────┤\n" +
                                    "│ Request ID   : {}\n" +
                                    "│ Interface    : {}\n" +
                                    "│ Method       : {}\n" +
                                    "│ Parameters   : {}\n" +
                                    "└──────────────────────────────────────────────────────────┘",
                                    req.getRequestId(),
                                    req.getInterfaceName(),
                                    req.getMethodName(),
                                    java.util.Arrays.toString(req.getParameters())
                            );
                        }
                    } else {
                        future.channel().close();
                        resultFuture.completeExceptionally(future.cause());
                        log.error("Client send message failed!", future.cause());
                    }
                });
            } else {
                throw new IllegalStateException("Channel is inactive: " + inetSocketAddress.toString());
            }
        } catch (Exception e) {
            resultFuture.completeExceptionally(e);
        }
        return resultFuture;
    }

    /**
     * 获取指定地址的 Channel。若无缓存或已失效，则重新连接。
     */
    private Channel getChannel(InetSocketAddress inetSocketAddress) {
        String key = inetSocketAddress.toString();
        if (channelMap.containsKey(key)) {
            Channel channel = channelMap.get(key);
            if (channel != null && channel.isActive()) {
                return channel;
            }
            channelMap.remove(key);
        }
        
        // 重新连接服务器并进行缓存
        log.info("Try to connect to server: {}", inetSocketAddress);
        ChannelFuture channelFuture = bootstrap.connect(inetSocketAddress);
        
        // 阻塞等待连接完成以同步获取 Channel
        channelFuture.awaitUninterruptibly();
        if (!channelFuture.isSuccess()) {
            log.error("Connect to server {} failed!", inetSocketAddress, channelFuture.cause());
            throw new RuntimeException("Connect to server failed: " + inetSocketAddress, channelFuture.cause());
        }
        
        Channel channel = channelFuture.channel();
        channelMap.put(key, channel);
        log.info("Successfully connected to server: {}", inetSocketAddress);
        return channel;
    }

    /**
     * 关闭客户端释放资源
     */
    public void close() {
        eventLoopGroup.shutdownGracefully();
    }
}
