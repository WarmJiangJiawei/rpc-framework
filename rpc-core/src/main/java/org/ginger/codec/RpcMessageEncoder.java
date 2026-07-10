package org.ginger.codec;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToByteEncoder;
import org.ginger.constants.RpcConstants;
import org.ginger.message.RpcMessage;
import org.ginger.message.RpcMessageType;
import org.ginger.serialize.Serializer;
import org.ginger.serialize.SerializerManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 自定义协议编码器
 *
 * <pre>
 * ------------------------------------------------------------------------------------------------------------------------
 * | Magic Number (4B) | Version (1B) | Msg Type (1B) | Codec (1B) | Padding (1B) | Full Length (4B) | Reserved (4B) | Request ID (8B) |
 * ------------------------------------------------------------------------------------------------------------------------
 * |                                                      Body Bytes                                                      |
 * |                                                 (Length: Full Length - 24)                                           |
 * ------------------------------------------------------------------------------------------------------------------------
 * </pre>
 *
 * @author ginger
 */
public class RpcMessageEncoder extends MessageToByteEncoder<RpcMessage> {
    private static final Logger log = LoggerFactory.getLogger(RpcMessageEncoder.class);

    @Override
    protected void encode(ChannelHandlerContext ctx, RpcMessage rpcMessage, ByteBuf out) throws Exception {
        try {
            RpcMessage.RpcHeader header = rpcMessage.getHeader();

            // 1. 写入魔数 (4 字节)
            out.writeBytes(header.getMagicNumber() != null ? header.getMagicNumber() : RpcConstants.MAGIC_NUMBER);

            // 2. 写入版本 (1 字节)
            out.writeByte(header.getVersion() != 0 ? header.getVersion() : RpcConstants.VERSION);

            // 3. 写入消息类型 (1 字节)
            byte messageType = header.getMessageType();
            out.writeByte(messageType);

            // 4. 写入序列化器标识 (1 字节)
            out.writeByte(header.getCodec());

            // 5. 写入填充字段用于对齐 (1 字节)
            out.writeByte(header.getPadding());

            // 6. 留出 4 字节用于写入包总长度 (Full Length)
            int writeIndex = out.writerIndex();
            out.writerIndex(writeIndex + 4);

            // 7. 写入保留扩展字段 (4 字节)
            out.writeInt(header.getReserved());

            // 8. 写入请求 ID (8 字节)
            out.writeLong(header.getRequestId());

            byte[] bodyBytes = null;
            // 9. 判断是否为心跳包，心跳包无包体，不执行序列化以节约性能
            if (messageType != RpcMessageType.HEARTBEAT_REQUEST && messageType != RpcMessageType.HEARTBEAT_RESPONSE) {
                Object body = rpcMessage.getBody();
                if (body != null) {
                    Serializer serializer = SerializerManager.getSerializer(header.getCodec());
                    bodyBytes = serializer.serialize(body);
                }
            }

            int bodyLength = 0;
            if (bodyBytes != null) {
                out.writeBytes(bodyBytes);
                bodyLength = bodyBytes.length;
            }

            // 10. 计算总包长度并回填
            int fullLength = RpcConstants.HEADER_LENGTH + bodyLength;
            int currentWriteIndex = out.writerIndex();
            out.writerIndex(writeIndex);
            out.writeInt(fullLength);
            out.writerIndex(currentWriteIndex);

            // 提取最终生成的完整二进制字节并对照打印
            int length = currentWriteIndex - writeIndex;
            byte[] packetBytes = new byte[length];
            out.getBytes(writeIndex, packetBytes);
            ProtocolPacketDumper.dump(packetBytes, rpcMessage, "SEND (发送)");

        } catch (Exception e) {
            log.error("Encode RpcMessage error!", e);
            throw e;
        }
    }
}
