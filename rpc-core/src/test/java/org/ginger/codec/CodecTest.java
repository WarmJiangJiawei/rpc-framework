package org.ginger.codec;

import io.netty.buffer.ByteBuf;
import io.netty.channel.embedded.EmbeddedChannel;
import org.ginger.constants.RpcConstants;
import org.ginger.message.RpcMessage;
import org.ginger.message.RpcMessageType;
import org.ginger.message.RpcRequest;
import org.junit.Assert;
import org.junit.Test;

/**
 * 协议编解码器测试用例
 *
 * @author ginger
 */
public class CodecTest {

    @Test
    public void testEncoderAndDecoder() {
        // 创建 Netty 嵌入式通道，加载解码器和编码器
        EmbeddedChannel channel = new EmbeddedChannel(
                new RpcMessageDecoder(),
                new RpcMessageEncoder()
        );

        RpcRequest request = RpcRequest.builder()
                .requestId("req-789")
                .interfaceName("org.ginger.service.UserService")
                .methodName("findUser")
                .parameters(new Object[]{"Alice"})
                .paramTypes(new Class<?>[]{String.class})
                .build();

        RpcMessage.RpcHeader header = RpcMessage.RpcHeader.builder()
                .magicNumber(RpcConstants.MAGIC_NUMBER)
                .version(RpcConstants.VERSION)
                .messageType(RpcMessageType.REQUEST)
                .codec((byte) 2) // Kryo
                .padding((byte) 5)
                .reserved(12345)
                .requestId(9999L)
                .build();

        RpcMessage message = RpcMessage.builder()
                .header(header)
                .body(request)
                .build();

        // 1. 测试编码：向 Channel 写入出站消息
        Assert.assertTrue(channel.writeOutbound(message));
        Object outboundMsg = channel.readOutbound();
        Assert.assertTrue(outboundMsg instanceof ByteBuf);

        // 2. 测试解码：向 Channel 传入前面编码出的字节流数据
        Assert.assertTrue(channel.writeInbound(outboundMsg));
        Object inboundMsg = channel.readInbound();
        Assert.assertTrue(inboundMsg instanceof RpcMessage);

        RpcMessage decodedMessage = (RpcMessage) inboundMsg;
        Assert.assertEquals(9999L, decodedMessage.getHeader().getRequestId());
        Assert.assertEquals(RpcMessageType.REQUEST, decodedMessage.getHeader().getMessageType());
        Assert.assertEquals((byte) 2, decodedMessage.getHeader().getCodec());
        Assert.assertEquals((byte) 5, decodedMessage.getHeader().getPadding());
        Assert.assertEquals(12345, decodedMessage.getHeader().getReserved());

        Assert.assertTrue(decodedMessage.getBody() instanceof RpcRequest);
        RpcRequest decodedRequest = (RpcRequest) decodedMessage.getBody();
        Assert.assertEquals("req-789", decodedRequest.getRequestId());
        Assert.assertEquals("org.ginger.service.UserService", decodedRequest.getInterfaceName());
        Assert.assertEquals("findUser", decodedRequest.getMethodName());
        Assert.assertEquals("Alice", decodedRequest.getParameters()[0]);
    }
}
