package org.ginger.im.common.codec;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import org.ginger.im.common.model.*;
import org.ginger.im.common.protocol.Command;
import org.ginger.im.common.protocol.Packet;
import org.ginger.serialize.Serializer;
import org.ginger.serialize.SerializerManager;

import java.util.Arrays;

/**
 * IM 自定义协议解码器，继承 LengthFieldBasedFrameDecoder 处理粘包、半包
 *
 * @author ginger
 */
public class IMPacketDecoder extends LengthFieldBasedFrameDecoder {

    public IMPacketDecoder() {
        // maxFrameLength: 8MB
        // lengthFieldOffset: 8 (magic: 4B + version: 1B + command: 1B + serializer: 1B + padding: 1B = 8B)
        // lengthFieldLength: 4 (fullLength: 4B)
        // lengthAdjustment: -12 (因为从 Frame 起始到包含 Full Length 字段本身长度恰好为 12 字节)
        // initialBytesToStrip: 0 (不截断任何字节，保留完整头部用于业务解析)
        super(8 * 1024 * 1024, 8, 4, -12, 0);
    }

    @Override
    protected Object decode(ChannelHandlerContext ctx, ByteBuf in) throws Exception {
        Object decoded = super.decode(ctx, in);
        if (decoded instanceof ByteBuf) {
            ByteBuf frame = (ByteBuf) decoded;
            try {
                return decodeFrame(frame);
            } finally {
                frame.release();
            }
        }
        return decoded;
    }

    private Packet decodeFrame(ByteBuf in) {
        // 提前拷贝一份二进制字节，用于左右对照分析输出
        byte[] packetBytes = new byte[in.readableBytes()];
        in.getBytes(in.readerIndex(), packetBytes);

        // 1. 读取魔数并校验
        byte[] magic = new byte[4];
        in.readBytes(magic);
        byte[] expectedMagic = {(byte) 'g', (byte) 'i', (byte) 'm', (byte) 'c'};
        if (!Arrays.equals(magic, expectedMagic)) {
            throw new IllegalArgumentException("Unknown magic number: " + Arrays.toString(magic));
        }

        // 2. 读取协议版本
        byte version = in.readByte();

        // 3. 读取指令代码
        byte cmd = in.readByte();

        // 4. 读取序列化算法标识
        byte serializerCode = in.readByte();

        // 5. 丢弃对齐填充字节
        in.readByte();

        // 6. 读取报文总长度
        int fullLength = in.readInt();

        // 7. 读取报文体字节并进行反序列化
        int bodyLength = fullLength - 12;
        byte[] bodyBytes = new byte[bodyLength];
        in.readBytes(bodyBytes);

        Serializer serializer = SerializerManager.getSerializer(serializerCode);
        Class<? extends Packet> clazz = getPacketClass(cmd);
        Packet packet = serializer.deserialize(bodyBytes, clazz);

        // 对照输出报文
        IMPacketDumper.dump(packetBytes, packet, "RECEIVE (接收)");

        return packet;
    }

    private Class<? extends Packet> getPacketClass(byte cmd) {
        switch (cmd) {
            case Command.LOGIN_REQUEST: return LoginRequest.class;
            case Command.LOGIN_RESPONSE: return LoginResponse.class;
            case Command.CHAT_MESSAGE: return ChatMessage.class;
            case Command.ADD_FRIEND_REQUEST: return AddFriendRequest.class;
            case Command.ADD_FRIEND_RESPONSE: return AddFriendResponse.class;
            case Command.CREATE_GROUP_REQUEST: return CreateGroupRequest.class;
            case Command.CREATE_GROUP_RESPONSE: return CreateGroupResponse.class;
            case Command.GROUP_CHAT_MESSAGE: return GroupChatMessage.class;
            case Command.HISTORY_REQUEST: return HistoryRequest.class;
            case Command.HISTORY_RESPONSE: return HistoryResponse.class;
            case Command.REGISTER_REQUEST: return RegisterRequest.class;
            case Command.REGISTER_RESPONSE: return RegisterResponse.class;
            case Command.FRIEND_STATUS_NOTIFICATION: return FriendStatusNotification.class;
            default: throw new IllegalArgumentException("Unknown IM command code: " + cmd);
        }
    }
}
