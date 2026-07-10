package org.ginger.im.client.sdk.handler;

import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import org.ginger.im.client.sdk.listener.IMMessageListener;
import org.ginger.im.common.model.*;
import org.ginger.im.common.protocol.Packet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * IM SDK 数据入站分发 Netty 处理器
 *
 * @author ginger
 */
@ChannelHandler.Sharable
public class IMClientSdkHandler extends SimpleChannelInboundHandler<Packet> {
    private static final Logger log = LoggerFactory.getLogger(IMClientSdkHandler.class);

    private final List<IMMessageListener> listeners;

    public IMClientSdkHandler(List<IMMessageListener> listeners) {
        this.listeners = listeners;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, Packet msg) {
        log.debug("SDK Handler received packet: {}", msg.getClass().getSimpleName());
        for (IMMessageListener listener : listeners) {
            try {
                if (msg instanceof LoginResponse) {
                    listener.onLoginResponse((LoginResponse) msg);
                } else if (msg instanceof ChatMessage) {
                    listener.onChatMessage((ChatMessage) msg);
                } else if (msg instanceof AddFriendResponse) {
                    listener.onAddFriendResponse((AddFriendResponse) msg);
                } else if (msg instanceof CreateGroupResponse) {
                    listener.onCreateGroupResponse((CreateGroupResponse) msg);
                } else if (msg instanceof GroupChatMessage) {
                    listener.onGroupChatMessage((GroupChatMessage) msg);
                }
            } catch (Exception e) {
                log.error("Error executing listener callback for packet type: [{}]", msg.getClass().getSimpleName(), e);
            }
        }
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        log.error("SDK Handler caught exception in connection", cause);
        ctx.close();
    }
}
