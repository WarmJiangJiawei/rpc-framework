package org.ginger.handler;

import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.handler.timeout.IdleState;
import io.netty.handler.timeout.IdleStateEvent;
import org.ginger.constants.RpcConstants;
import org.ginger.message.RpcMessage;
import org.ginger.message.RpcMessageType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 服务端心跳事件处理器
 *
 * @author ginger
 */
public class NettyServerHeartbeatHandler extends ChannelInboundHandlerAdapter {
    private static final Logger log = LoggerFactory.getLogger(NettyServerHeartbeatHandler.class);

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        if (msg instanceof RpcMessage) {
            RpcMessage rpcMessage = (RpcMessage) msg;
            byte messageType = rpcMessage.getHeader().getMessageType();

            // 如果收到的是 PING 心跳请求，直接响应 PONG
            if (messageType == RpcMessageType.HEARTBEAT_REQUEST) {
                log.debug("Server received heartbeat request (PING) from client: {}", ctx.channel().remoteAddress());

                RpcMessage.RpcHeader responseHeader = RpcMessage.RpcHeader.builder()
                        .magicNumber(RpcConstants.MAGIC_NUMBER)
                        .version(RpcConstants.VERSION)
                        .messageType(RpcMessageType.HEARTBEAT_RESPONSE)
                        .codec(rpcMessage.getHeader().getCodec()) // 保持一致的序列化，虽然心跳无包体
                        .requestId(rpcMessage.getHeader().getRequestId())
                        .build();

                RpcMessage responseMessage = RpcMessage.builder()
                        .header(responseHeader)
                        .body(RpcConstants.PONG)
                        .build();

                // 写入并冲刷响应，若失败则关闭连接
                ctx.writeAndFlush(responseMessage).addListener(ChannelFutureListener.CLOSE_ON_FAILURE);
                return;
            }
        }
        super.channelRead(ctx, msg);
    }

    @Override
    public void userEventTriggered(ChannelHandlerContext ctx, Object evt) throws Exception {
        if (evt instanceof IdleStateEvent) {
            IdleStateEvent idleStateEvent = (IdleStateEvent) evt;
            // 服务端检测读超时：在指定时间内没有收到任何客户端请求或心跳，判定网络异常或客户端死机，主动关闭通道
            if (idleStateEvent.state() == IdleState.READER_IDLE) {
                log.warn("Idle limit exceeded (READER_IDLE), close connection: {}", ctx.channel().remoteAddress());
                ctx.close();
            }
        } else {
            super.userEventTriggered(ctx, evt);
        }
    }
}
