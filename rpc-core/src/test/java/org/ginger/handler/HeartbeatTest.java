package org.ginger.handler;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.timeout.IdleStateEvent;
import org.ginger.constants.RpcConstants;
import org.ginger.message.RpcMessage;
import org.ginger.message.RpcMessageType;
import org.junit.Assert;
import org.junit.Test;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 心跳与回复逻辑测试用例
 *
 * @author ginger
 */
public class HeartbeatTest {

    @Test
    public void testServerHeartbeatResponse() {
        EmbeddedChannel channel = new EmbeddedChannel(new NettyServerHeartbeatHandler());

        // 构造一个 PING 消息帧
        RpcMessage.RpcHeader header = RpcMessage.RpcHeader.builder()
                .magicNumber(RpcConstants.MAGIC_NUMBER)
                .version(RpcConstants.VERSION)
                .messageType(RpcMessageType.HEARTBEAT_REQUEST)
                .codec((byte) 1)
                .requestId(-1L)
                .build();
        RpcMessage pingMessage = RpcMessage.builder()
                .header(header)
                .body(RpcConstants.PING)
                .build();

        // 写入入站数据 (Server 收到 PING)
        // 应该被 NettyServerHeartbeatHandler 消耗掉，不会向下游传播，因此返回 false
        Assert.assertFalse(channel.writeInbound(pingMessage)); 
        
        // 读取出站数据 (Server 应该写回 PONG)
        Object outboundMsg = channel.readOutbound();
        Assert.assertTrue(outboundMsg instanceof RpcMessage);
        
        RpcMessage pongMessage = (RpcMessage) outboundMsg;
        Assert.assertEquals(RpcMessageType.HEARTBEAT_RESPONSE, pongMessage.getHeader().getMessageType());
        Assert.assertEquals(RpcConstants.PONG, pongMessage.getBody());
    }

    @Test
    public void testServerReaderIdleClose() {
        EmbeddedChannel channel = new EmbeddedChannel(new NettyServerHeartbeatHandler());
        Assert.assertTrue(channel.isOpen());

        // 手动向 Channel 触发 READER_IDLE 超时事件
        channel.pipeline().fireUserEventTriggered(IdleStateEvent.READER_IDLE_STATE_EVENT);

        // 检测通道是否已被自动关闭
        Assert.assertFalse(channel.isOpen());
    }

    @Test
    public void testClientHeartbeatRequestOnIdle() {
        EmbeddedChannel channel = new EmbeddedChannel(new NettyClientHeartbeatHandler((byte) 1));

        // 手动向 Channel 触发 WRITER_IDLE 超时事件
        channel.pipeline().fireUserEventTriggered(IdleStateEvent.WRITER_IDLE_STATE_EVENT);

        // 读取出站数据 (Client 应当自动触发发送 PING 请求)
        Object outboundMsg = channel.readOutbound();
        Assert.assertTrue(outboundMsg instanceof RpcMessage);

        RpcMessage pingMessage = (RpcMessage) outboundMsg;
        Assert.assertEquals(RpcMessageType.HEARTBEAT_REQUEST, pingMessage.getHeader().getMessageType());
        Assert.assertEquals(RpcConstants.PING, pingMessage.getBody());
    }

    @Test
    public void testClientSwallowPong() {
        AtomicBoolean nextHandlerCalled = new AtomicBoolean(false);
        
        EmbeddedChannel channel = new EmbeddedChannel(
                new NettyClientHeartbeatHandler((byte) 1),
                new ChannelInboundHandlerAdapter() {
                    @Override
                    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
                        nextHandlerCalled.set(true);
                        super.channelRead(ctx, msg);
                    }
                }
        );

        // 构造一个 PONG 消息帧
        RpcMessage.RpcHeader header = RpcMessage.RpcHeader.builder()
                .magicNumber(RpcConstants.MAGIC_NUMBER)
                .version(RpcConstants.VERSION)
                .messageType(RpcMessageType.HEARTBEAT_RESPONSE)
                .codec((byte) 1)
                .requestId(-1L)
                .build();
        RpcMessage pongMessage = RpcMessage.builder()
                .header(header)
                .body(RpcConstants.PONG)
                .build();

        // 写入入站数据 (Client 收到 PONG)
        channel.writeInbound(pongMessage);

        // PONG 消息应当被 NettyClientHeartbeatHandler 拦截并消耗（吞掉），下一个业务 Handler 不应该接收到
        Assert.assertFalse(nextHandlerCalled.get());
    }
}
