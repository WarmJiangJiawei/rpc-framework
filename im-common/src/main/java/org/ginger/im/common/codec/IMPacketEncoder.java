package org.ginger.im.common.codec;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToByteEncoder;
import org.ginger.im.common.protocol.Packet;
import org.ginger.serialize.Serializer;
import org.ginger.serialize.SerializerManager;

/**
 * IM 自定义协议编码器
 *
 * @author ginger
 */
public class IMPacketEncoder extends MessageToByteEncoder<Packet> {

    @Override
    protected void encode(ChannelHandlerContext ctx, Packet packet, ByteBuf out) throws Exception {
        int writeIndex = out.writerIndex();

        // 1. 写入魔数 (4 字节)
        out.writeBytes(packet.getMagicNumber());

        // 2. 写入协议版本号 (1 字节)
        out.writeByte(packet.getVersion());

        // 3. 写入指令类型 (1 字节)
        out.writeByte(packet.getCommand());

        // 4. 写入序列化类型 (1 字节)
        out.writeByte(packet.getSerializerCode());

        // 5. 写入填充字段 (1 字节)
        out.writeByte(0);

        // 6. 预留 4 字节以回填报文总长度
        out.writerIndex(writeIndex + 12);

        // 7. 序列化消息体并写入
        Serializer serializer = SerializerManager.getSerializer(packet.getSerializerCode());
        byte[] bodyBytes = serializer.serialize(packet);
        out.writeBytes(bodyBytes);

        // 8. 重新计算并回填长度
        int currentWriteIndex = out.writerIndex();
        int fullLength = 12 + bodyBytes.length;
        out.writerIndex(writeIndex + 8);
        out.writeInt(fullLength);
        out.writerIndex(currentWriteIndex);

        // 9. 提取对应的二进制数组，对照输出打印
        byte[] packetBytes = new byte[fullLength];
        out.getBytes(writeIndex, packetBytes);
        IMPacketDumper.dump(packetBytes, packet, "SEND (发送)");
    }
}
