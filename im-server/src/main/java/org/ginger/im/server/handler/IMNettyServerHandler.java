package org.ginger.im.server.handler;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import org.ginger.im.common.protocol.Packet;
import org.ginger.im.server.disruptor.DisruptorQueue;
import org.ginger.im.server.session.LocalSessionManager;
import org.ginger.im.server.session.RedisSessionRouter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * IM 服务端数据入站 Netty 处理器
 * 极简设计：I/O 线程只负责接收和推入 Disruptor，实现网络层与业务处理层的彻底解耦
 *
 * @author ginger
 */
public class IMNettyServerHandler extends SimpleChannelInboundHandler<Packet> {
    private static final Logger log = LoggerFactory.getLogger(IMNettyServerHandler.class);

    private final DisruptorQueue disruptorQueue;

    public IMNettyServerHandler(DisruptorQueue disruptorQueue) {
        this.disruptorQueue = disruptorQueue;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, Packet msg) {
        log.debug("Netty EventLoop received packet from client, publishing to Disruptor...");
        // 投递到 Disruptor 进行无锁分发消费
        disruptorQueue.publish(msg, ctx);
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) {
        log.info("Connection inactive: [{}]", ctx.channel().remoteAddress());
        cleanUserSession(ctx);
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        log.error("Exception caught in Netty pipeline for remote address [{}]", ctx.channel().remoteAddress(), cause);
        cleanUserSession(ctx);
        ctx.close();
    }

    /**
     * 清空在线会话缓存（当网络断开时）
     */
    private void cleanUserSession(ChannelHandlerContext ctx) {
        String userId = LocalSessionManager.getUserId(ctx.channel());
        if (userId != null) {
            log.info("User [{}] went offline, cleaning up local and Redis sessions.", userId);
            LocalSessionManager.unbindSession(ctx.channel());
            RedisSessionRouter.unbindSession(userId);
            // 广播好友下线通知
            org.ginger.im.server.session.SessionStatusBroadcaster.broadcast(userId, false);
        }
    }
}
