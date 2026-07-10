package org.ginger.codec;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import org.ginger.constants.RpcConstants;
import org.ginger.message.RpcMessage;
import org.ginger.message.RpcMessageType;
import org.ginger.message.RpcRequest;
import org.ginger.message.RpcResponse;
import org.ginger.serialize.Serializer;
import org.ginger.serialize.SerializerManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Arrays;

/**
 * 自定义协议解码器，继承 LengthFieldBasedFrameDecoder 解决 TCP 粘包/半包问题
 *
 * @author ginger
 */
public class RpcMessageDecoder extends LengthFieldBasedFrameDecoder {
    private static final Logger log = LoggerFactory.getLogger(RpcMessageDecoder.class);

    public RpcMessageDecoder() {
        // maxFrameLength: 8MB
        // lengthFieldOffset: 5 (magic 4B + version 1B)
        // lengthFieldLength: 4
        // lengthAdjustment: -9
        // initialBytesToStrip: 0 (不截断，保留完整头部便于实际解析)
        super(RpcConstants.MAX_FRAME_LENGTH, RpcConstants.LENGTH_FIELD_OFFSET, RpcConstants.LENGTH_FIELD_LENGTH,
                RpcConstants.LENGTH_ADJUSTMENT, RpcConstants.INITIAL_BYTES_TO_STRIP);
    }

    @Override
    protected Object decode(ChannelHandlerContext ctx, ByteBuf in) throws Exception {
        Object decoded = super.decode(ctx, in);
        if (decoded instanceof ByteBuf) {
            ByteBuf frame = (ByteBuf) decoded;
            try {
                return decodeFrame(frame);
            } catch (Exception e) {
                log.error("Decode RpcMessage frame error!", e);
                throw e;
            } finally {
                frame.release();
            }
        }
        return decoded;
    }

    private RpcMessage decodeFrame(ByteBuf in) {
        // 提前拷贝出当前完整的二进制字节流，用于后续对照打印
        byte[] packetBytes = new byte[in.readableBytes()];
        in.getBytes(in.readerIndex(), packetBytes);

        // 1. 读取魔数并校验
        byte[] magic = new byte[RpcConstants.MAGIC_NUMBER.length];
        in.readBytes(magic);
        if (!Arrays.equals(magic, RpcConstants.MAGIC_NUMBER)) {
            throw new IllegalArgumentException("Unknown magic number: " + Arrays.toString(magic));
        }

        // 2. 读取协议版本并校验
        byte version = in.readByte();
        if (version != RpcConstants.VERSION) {
            throw new IllegalArgumentException("Compare version failed, version: " + version);
        }

        // 3. 读取消息类型
        byte messageType = in.readByte();

        // 4. 读取序列化器标识
        byte codec = in.readByte();

        // 5. 读取填充字段并丢弃或校验
        byte padding = in.readByte();

        // 6. 读取报文总长度
        int fullLength = in.readInt();

        // 7. 读取保留扩展字段
        int reserved = in.readInt();

        // 8. 读取请求 ID
        long requestId = in.readLong();

        RpcMessage.RpcHeader header = RpcMessage.RpcHeader.builder()
                .magicNumber(magic)
                .version(version)
                .messageType(messageType)
                .codec(codec)
                .padding(padding)
                .fullLength(fullLength)
                .reserved(reserved)
                .requestId(requestId)
                .build();

        RpcMessage rpcMessage = RpcMessage.builder()
                .header(header)
                .build();

        // 7. 处理心跳报文，直接填充消息体，避免运行反序列化
        if (messageType == RpcMessageType.HEARTBEAT_REQUEST) {
            rpcMessage.setBody(RpcConstants.PING);
            return rpcMessage;
        }
        if (messageType == RpcMessageType.HEARTBEAT_RESPONSE) {
            rpcMessage.setBody(RpcConstants.PONG);
            return rpcMessage;
        }

        // 8. 解析普通消息的包体
        int bodyLength = fullLength - RpcConstants.HEADER_LENGTH;
        if (bodyLength > 0) {
            byte[] bodyBytes = new byte[bodyLength];
            in.readBytes(bodyBytes);

            Serializer serializer = SerializerManager.getSerializer(codec);

            Class<?> clazz;
            if (messageType == RpcMessageType.REQUEST) {
                clazz = RpcRequest.class;
            } else if (messageType == RpcMessageType.RESPONSE) {
                clazz = RpcResponse.class;
            } else {
                throw new IllegalArgumentException("Unknown message type: " + messageType);
            }

            Object body = serializer.deserialize(bodyBytes, clazz);
            rpcMessage.setBody(body);
        }

        ProtocolPacketDumper.dump(packetBytes, rpcMessage, "RECEIVE (接收)");
        return rpcMessage;
    }
}
