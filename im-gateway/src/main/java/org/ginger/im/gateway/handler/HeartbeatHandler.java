package org.ginger.im.gateway.handler;

import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.handler.timeout.IdleStateEvent;
import lombok.extern.slf4j.Slf4j;

/**
 * Netty 心跳空闲连接检测拦截处理器
 * 用于自动剔除由于断网、电量耗尽等导致的僵尸 TCP 残留物理连接
 *
 * @author ginger
 */
@Slf4j
@ChannelHandler.Sharable
public class HeartbeatHandler extends ChannelInboundHandlerAdapter {

    @Override
    public void userEventTriggered(ChannelHandlerContext ctx, Object evt) throws Exception {
        if (evt instanceof IdleStateEvent) {
            IdleStateEvent event = (IdleStateEvent) evt;
            String channelId = ctx.channel().id().asShortText();
            
            switch (event.state()) {
                case READER_IDLE:
                    log.warn("[Heartbeat] Channel [{}] read idle timeout triggered. No heartbeat received from client. Closing connection.", 
                            channelId);
                    // 主动关闭僵尸长连接，回收系统 FD 与内存资源
                    ctx.close();
                    break;
                case WRITER_IDLE:
                    // 服务端写空闲一般不需要强行断连，此处可选择性忽略
                    break;
                case ALL_IDLE:
                    break;
            }
        } else {
            super.userEventTriggered(ctx, evt);
        }
    }
}
