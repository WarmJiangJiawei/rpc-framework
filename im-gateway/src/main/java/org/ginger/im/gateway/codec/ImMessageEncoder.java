package org.ginger.im.gateway.codec;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToByteEncoder;

/**
 * 自定义 TCP 二进制协议编码器
 * 将出站的 ImProtocolMessage 实体对象转换为二进制字节流写入 ByteBuf
 *
 * @author ginger
 */
public class ImMessageEncoder extends MessageToByteEncoder<ImProtocolMessage> {

    @Override
    protected void encode(ChannelHandlerContext ctx, ImProtocolMessage msg, ByteBuf out) throws Exception {
        // 1. 依次将魔数、版本、指令、长度、负载二进制内容写入 ByteBuf 缓冲区中
        out.writeInt(msg.getMagicNumber());
        out.writeByte(msg.getVersion());
        out.writeByte(msg.getCommand());
        out.writeInt(msg.getLength());
        out.writeBytes(msg.getPayload());
    }
}
