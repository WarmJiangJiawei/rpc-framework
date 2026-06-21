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
 * 客户端心跳事件处理器
 *
 * @author ginger
 */
public class NettyClientHeartbeatHandler extends ChannelInboundHandlerAdapter {
    private static final Logger log = LoggerFactory.getLogger(NettyClientHeartbeatHandler.class);

    /**
     * 默认使用的序列化算法 code，发送心跳时附带在 header 中
     */
    private final byte defaultCodec;

    public NettyClientHeartbeatHandler(byte defaultCodec) {
        this.defaultCodec = defaultCodec;
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        if (msg instanceof RpcMessage) {
            RpcMessage rpcMessage = (RpcMessage) msg;
            byte messageType = rpcMessage.getHeader().getMessageType();

            // 如果收到的是心跳响应 (PONG)，吞掉此消息，不向 Pipeline 后续处理器传播
            if (messageType == RpcMessageType.HEARTBEAT_RESPONSE) {
                log.debug("Client received heartbeat response (PONG) from server: {}", ctx.channel().remoteAddress());
                return;
            }
        }
        super.channelRead(ctx, msg);
    }

    @Override
    public void userEventTriggered(ChannelHandlerContext ctx, Object evt) throws Exception {
        if (evt instanceof IdleStateEvent) {
            IdleStateEvent idleStateEvent = (IdleStateEvent) evt;
            // 客户端检测写超时：如果一段时间内没有向服务端写入任何消息，则主动发送心跳包 (PING)
            if (idleStateEvent.state() == IdleState.WRITER_IDLE) {
                log.debug("Write idle detected (WRITER_IDLE), sending heartbeat request (PING) to server: {}", ctx.channel().remoteAddress());

                RpcMessage.RpcHeader header = RpcMessage.RpcHeader.builder()
                        .magicNumber(RpcConstants.MAGIC_NUMBER)
                        .version(RpcConstants.VERSION)
                        .messageType(RpcMessageType.HEARTBEAT_REQUEST)
                        .codec(defaultCodec)
                        .requestId(-1) // 心跳请求无需关联实际业务 Request ID，设为 -1
                        .build();

                RpcMessage heartbeatMessage = RpcMessage.builder()
                        .header(header)
                        .body(RpcConstants.PING)
                        .build();

                // 发送心跳包，若发送失败则关闭通道
                ctx.writeAndFlush(heartbeatMessage).addListener(ChannelFutureListener.CLOSE_ON_FAILURE);
            }
        } else {
            super.userEventTriggered(ctx, evt);
        }
    }
}
