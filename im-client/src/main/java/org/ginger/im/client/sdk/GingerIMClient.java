package org.ginger.im.client.sdk;

import io.netty.bootstrap.Bootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import org.ginger.im.client.sdk.handler.IMClientSdkHandler;
import org.ginger.im.client.sdk.listener.IMMessageListener;
import org.ginger.im.common.codec.IMPacketDecoder;
import org.ginger.im.common.codec.IMPacketEncoder;
import org.ginger.im.common.model.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Ginger IM Client SDK 主客户端入口类
 *
 * @author ginger
 */
public class GingerIMClient {
    private static final Logger log = LoggerFactory.getLogger(GingerIMClient.class);

    private final String host;
    private final int port;
    private final List<IMMessageListener> listeners = new CopyOnWriteArrayList<>();
    private final byte serializerCode;

    private EventLoopGroup group;
    private Channel channel;
    private IMClientSdkHandler sdkHandler;

    public GingerIMClient(String host, int port) {
        this(host, port, (byte) 2); // 默认使用 Kryo 序列化
    }

    public GingerIMClient(String host, int port, byte serializerCode) {
        this.host = host;
        this.port = port;
        this.serializerCode = serializerCode;
    }

    /**
     * 建立与 IM 网关的长连接
     */
    public synchronized void connect() {
        if (channel != null && channel.isActive()) {
            return;
        }

        this.group = new NioEventLoopGroup();
        this.sdkHandler = new IMClientSdkHandler(listeners);

        try {
            Bootstrap b = new Bootstrap();
            b.group(group)
                    .channel(NioSocketChannel.class)
                    .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 5000)
                    .handler(new ChannelInitializer<SocketChannel>() {
                        @Override
                        protected void initChannel(SocketChannel ch) {
                            ChannelPipeline pipeline = ch.pipeline();
                            pipeline.addLast(new IMPacketDecoder());
                            pipeline.addLast(new IMPacketEncoder());
                            pipeline.addLast(sdkHandler);
                        }
                    });

            ChannelFuture future = b.connect(host, port).sync();
            this.channel = future.channel();
            log.info("IM Client SDK successfully connected to gateway at [{}:{}]", host, port);
        } catch (Exception e) {
            log.error("IM Client SDK failed to connect to gateway at [{}:{}]", host, port, e);
            disconnect();
            throw new RuntimeException("IM connection failed", e);
        }
    }

    /**
     * 发送登录上线请求
     */
    public void login(String userId) {
        ensureActive();
        LoginRequest request = LoginRequest.builder()
                .userId(userId)
                .username(userId)
                .build();
        request.setSerializerCode(serializerCode);
        channel.writeAndFlush(request);
        log.info("Sent login request for user: [{}]", userId);
    }

    /**
     * 发送单聊私信消息
     */
    public void sendPrivateMessage(String toUserId, String message, int msgType) {
        ensureActive();
        ChatMessage request = ChatMessage.builder()
                .fromUserId(getCurrentUser()) // 在 SDK 接口组装时需传入真实发送者
                .toUserId(toUserId)
                .message(message)
                .msgType(msgType)
                .build();
        request.setSerializerCode(serializerCode);
        channel.writeAndFlush(request);
        log.info("Sent private message to [{}], type: [{}]", toUserId, msgType);
    }

    /**
     * 发送群聊消息
     */
    public void sendGroupMessage(String toGroupId, String message, int msgType) {
        ensureActive();
        GroupChatMessage request = GroupChatMessage.builder()
                .toGroupId(toGroupId)
                .message(message)
                .msgType(msgType)
                .build();
        request.setSerializerCode(serializerCode);
        channel.writeAndFlush(request);
        log.info("Sent group message to group [{}], type: [{}]", toGroupId, msgType);
    }

    /**
     * 添加好友
     */
    public void addFriend(String friendId) {
        ensureActive();
        AddFriendRequest request = AddFriendRequest.builder()
                .friendId(friendId)
                .build();
        request.setSerializerCode(serializerCode);
        channel.writeAndFlush(request);
        log.info("Sent add friend request to: [{}]", friendId);
    }

    /**
     * 新建群聊
     */
    public void createGroup(String groupId, String groupName, List<String> memberIds) {
        ensureActive();
        CreateGroupRequest request = CreateGroupRequest.builder()
                .groupId(groupId)
                .groupName(groupName)
                .memberIds(memberIds)
                .build();
        request.setSerializerCode(serializerCode);
        channel.writeAndFlush(request);
        log.info("Sent create group request: [{}] members count: [{}]", groupName, memberIds.size());
    }

    /**
     * 注册事件监听器
     */
    public void registerListener(IMMessageListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    /**
     * 注销监听器
     */
    public void unregisterListener(IMMessageListener listener) {
        listeners.remove(listener);
    }

    /**
     * 检查连接是否可用
     */
    private void ensureActive() {
        if (channel == null || !channel.isActive()) {
            throw new IllegalStateException("IM connection is inactive. Call connect() first.");
        }
    }

    private String getCurrentUser() {
        // SDK 内部简单占位，单聊消息由服务端分发或者由接口参数传入
        return "";
    }

    /**
     * 关闭 SDK 长连接与线程池
     */
    public synchronized void disconnect() {
        if (channel != null) {
            try {
                channel.close().sync();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                channel = null;
            }
        }
        if (group != null) {
            group.shutdownGracefully();
            group = null;
        }
        log.info("IM Client SDK connection closed gracefully.");
    }
}
