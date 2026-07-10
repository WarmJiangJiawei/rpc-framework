package org.ginger.im.common.codec;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToMessageCodec;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import io.netty.handler.codec.http.websocketx.WebSocketFrame;
import org.ginger.im.common.model.*;
import org.ginger.im.common.protocol.Command;
import org.ginger.im.common.protocol.Packet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Netty 处理器：用于 WebSocket 文本帧 (JSON) 与 IM 协议业务对象 (Packet) 的双向编解码
 * 网页端使用纯净的 JSON 格式传输，不含任何 Java 类路径多态信息。
 *
 * @author ginger
 */
@ChannelHandler.Sharable
public class WebSocketPacketCodec extends MessageToMessageCodec<WebSocketFrame, Packet> {
    private static final Logger log = LoggerFactory.getLogger(WebSocketPacketCodec.class);

    // 网页端直接使用不含 DefaultTyping 自动推导的 ObjectMapper，确保序列化与反序列化为纯净的对象格式
    private final ObjectMapper objectMapper = new ObjectMapper()
            .configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    @Override
    protected void encode(ChannelHandlerContext ctx, Packet msg, List<Object> out) {
        log.debug("Encoding Packet [{}] to WebSocket Text Frame...", msg.getClass().getSimpleName());

        try {
            // 1. 序列化为 JSON 字节数组 (纯净的 JSON 对象)
            byte[] bytes = objectMapper.writeValueAsBytes(msg);
            String jsonText = new String(bytes, StandardCharsets.UTF_8);

            // 2. 注入 command 属性，方便前端 JS 识别消息类别进行路由
            if (!jsonText.contains("\"command\"")) {
                jsonText = jsonText.substring(0, jsonText.length() - 1) + ",\"command\":" + msg.getCommand() + "}";
            }

            out.add(new TextWebSocketFrame(jsonText));
        } catch (Exception e) {
            log.error("Failed to encode WebSocket packet!", e);
        }
    }

    @Override
    protected void decode(ChannelHandlerContext ctx, WebSocketFrame msg, List<Object> out) {
        if (msg instanceof TextWebSocketFrame) {
            String jsonText = ((TextWebSocketFrame) msg).text();
            log.info("Decoding WebSocket text frame: {}", jsonText);

            try {
                // 1. 提取 JSON 中的 command 字段以决定反序列化的 Class 类型
                byte command = extractCommand(jsonText);
                Class<? extends Packet> clazz = getPacketClass(command);

                // 2. 反序列化成具体的 Packet 消息实体 (支持纯净 JSON 对象的映射)
                Packet packet = objectMapper.readValue(jsonText.getBytes(StandardCharsets.UTF_8), clazz);
                packet.setSerializerCode((byte) 1); // 强制标记为 JSON 序列化

                out.add(packet);
            } catch (Exception e) {
                log.error("Failed to decode WebSocket packet!", e);
                ctx.fireExceptionCaught(e); // 向上传递异常以便排查
            }
        }
    }

    private byte extractCommand(String jsonText) {
        int index = jsonText.indexOf("\"command\"");
        if (index == -1) {
            throw new IllegalArgumentException("WebSocket packet JSON lacks 'command' field! " + jsonText);
        }
        int colonIndex = jsonText.indexOf(":", index);
        int commaIndex = jsonText.indexOf(",", colonIndex);
        int braceIndex = jsonText.indexOf("}", colonIndex);
        int endIndex = Math.min(
                commaIndex == -1 ? Integer.MAX_VALUE : commaIndex,
                braceIndex == -1 ? Integer.MAX_VALUE : braceIndex
        );
        String commandStr = jsonText.substring(colonIndex + 1, endIndex).trim();
        return Byte.parseByte(commandStr);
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
            default: throw new IllegalArgumentException("Unknown command code for WebSocket: " + cmd);
        }
    }
}
