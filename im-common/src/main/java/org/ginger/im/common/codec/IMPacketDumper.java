package org.ginger.im.common.codec;

import org.ginger.im.common.model.*;
import org.ginger.im.common.protocol.Packet;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * IM 自定义协议报文二进制与解码内容对照打印工具
 *
 * @author ginger
 */
public class IMPacketDumper {

    public static void dump(byte[] bytes, Packet packet, String action) {
        if (bytes == null || bytes.length < 12) {
            return;
        }

        StringBuilder sb = new StringBuilder();
        sb.append("\n");
        sb.append("================================================================================\n");
        sb.append(String.format("  [IM 协议分析仪] 动作: %s | 报文总长度: %d 字节\n", action, bytes.length));
        sb.append("================================================================================\n");
        sb.append(String.format("%-34s | %-41s\n", " 二进制报文内容 (HEX)", " IM 头部解码字段 (DECODED HEADER)"));
        sb.append("-----------------------------------+--------------------------------------------\n");

        // 1. 魔数 (0-3 字节)
        sb.append(String.format("%-34s | %-41s\n", 
                toHex(bytes, 0, 4), 
                "Magic Number : " + new String(bytes, 0, 4, StandardCharsets.UTF_8) + " (IM 魔数)"));

        // 2. 版本号 (4 字节)
        sb.append(String.format("%-34s | %-41s\n", 
                toHex(bytes, 4, 1), 
                "Version      : " + bytes[4]));

        // 3. 命令类型 (5 字节)
        byte cmd = bytes[5];
        String cmdStr = getCommandString(cmd);
        sb.append(String.format("%-34s | %-41s\n", 
                toHex(bytes, 5, 1), 
                "Command      : " + cmd + " (" + cmdStr + ")"));

        // 4. 序列化算法 (6 字节)
        byte serializer = bytes[6];
        String serializerStr = getSerializerString(serializer);
        sb.append(String.format("%-34s | %-41s\n", 
                toHex(bytes, 6, 1), 
                "Serializer   : " + serializer + " (" + serializerStr + ")"));

        // 5. 对齐填充 (7 字节)
        sb.append(String.format("%-34s | %-41s\n", 
                toHex(bytes, 7, 1), 
                "Padding      : " + bytes[7]));

        // 6. 报文总长度 (8-11 字节)
        int fullLength = readInt(bytes, 8);
        sb.append(String.format("%-34s | %-41s\n", 
                toHex(bytes, 8, 4), 
                "Full Length  : " + fullLength + " bytes"));

        sb.append("-----------------------------------+--------------------------------------------\n");
        sb.append(String.format("%-34s | %-41s\n", " 报文体二进制内容 (BODY HEX)", " 报文体解码内容 (DECODED BODY)"));
        sb.append("-----------------------------------+--------------------------------------------\n");

        // 7. 格式化 Body 的二进制内容
        int bodyLength = bytes.length - 12;
        List<String> bodyHexLines = new ArrayList<>();
        if (bodyLength > 0) {
            int offset = 12;
            while (offset < bytes.length) {
                int len = Math.min(10, bytes.length - offset);
                bodyHexLines.add(toHex(bytes, offset, len));
                offset += len;
            }
        } else {
            bodyHexLines.add("(No Body Bytes)");
        }

        // 8. 格式化 Body 的解码字段
        List<String> bodyDecodedLines = new ArrayList<>();
        if (packet instanceof LoginRequest) {
            LoginRequest req = (LoginRequest) packet;
            bodyDecodedLines.add("Type: LoginRequest (登录请求)");
            bodyDecodedLines.add("  userId   : " + req.getUserId());
            bodyDecodedLines.add("  username : " + req.getUsername());
        } else if (packet instanceof LoginResponse) {
            LoginResponse resp = (LoginResponse) packet;
            bodyDecodedLines.add("Type: LoginResponse (登录响应)");
            bodyDecodedLines.add("  success  : " + resp.isSuccess());
            bodyDecodedLines.add("  message  : " + resp.getMessage());
        } else if (packet instanceof ChatMessage) {
            ChatMessage msg = (ChatMessage) packet;
            bodyDecodedLines.add("Type: ChatMessage (单聊消息)");
            bodyDecodedLines.add("  fromUser : " + msg.getFromUserId());
            bodyDecodedLines.add("  toUserId : " + msg.getToUserId());
            bodyDecodedLines.add("  message  : " + msg.getMessage());
            bodyDecodedLines.add("  msgType  : " + msg.getMsgType());
        } else if (packet instanceof AddFriendRequest) {
            AddFriendRequest req = (AddFriendRequest) packet;
            bodyDecodedLines.add("Type: AddFriendRequest (添加好友请求)");
            bodyDecodedLines.add("  userId   : " + req.getUserId());
            bodyDecodedLines.add("  friendId : " + req.getFriendId());
        } else if (packet instanceof AddFriendResponse) {
            AddFriendResponse resp = (AddFriendResponse) packet;
            bodyDecodedLines.add("Type: AddFriendResponse (添加好友响应)");
            bodyDecodedLines.add("  success  : " + resp.isSuccess());
            bodyDecodedLines.add("  friendId : " + resp.getFriendId());
            bodyDecodedLines.add("  friends  : " + resp.getFriends());
        } else if (packet instanceof CreateGroupRequest) {
            CreateGroupRequest req = (CreateGroupRequest) packet;
            bodyDecodedLines.add("Type: CreateGroupRequest (创建群聊请求)");
            bodyDecodedLines.add("  groupId  : " + req.getGroupId());
            bodyDecodedLines.add("  name     : " + req.getGroupName());
            bodyDecodedLines.add("  members  : " + req.getMemberIds());
        } else if (packet instanceof CreateGroupResponse) {
            CreateGroupResponse resp = (CreateGroupResponse) packet;
            bodyDecodedLines.add("Type: CreateGroupResponse (创建群聊响应)");
            bodyDecodedLines.add("  success  : " + resp.isSuccess());
            bodyDecodedLines.add("  groupId  : " + resp.getGroupId());
            bodyDecodedLines.add("  members  : " + resp.getMemberIds());
        } else if (packet instanceof GroupChatMessage) {
            GroupChatMessage msg = (GroupChatMessage) packet;
            bodyDecodedLines.add("Type: GroupChatMessage (群聊消息)");
            bodyDecodedLines.add("  fromUser : " + msg.getFromUserId());
            bodyDecodedLines.add("  groupId  : " + msg.getToGroupId());
            bodyDecodedLines.add("  message  : " + msg.getMessage());
            bodyDecodedLines.add("  msgType  : " + msg.getMsgType());
        } else {
            bodyDecodedLines.add("Type: " + packet.getClass().getSimpleName());
            bodyDecodedLines.add("Content: " + packet.toString());
        }

        // 9. 左右合并对齐输出
        int maxLines = Math.max(bodyHexLines.size(), bodyDecodedLines.size());
        for (int i = 0; i < maxLines; i++) {
            String hexLine = i < bodyHexLines.size() ? bodyHexLines.get(i) : "";
            String decodedLine = i < bodyDecodedLines.size() ? bodyDecodedLines.get(i) : "";
            sb.append(String.format("%-34s | %-41s\n", hexLine, decodedLine));
        }

        sb.append("================================================================================\n");
        System.out.print(sb.toString());
    }

    private static String toHex(byte[] bytes, int offset, int length) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < length; i++) {
            sb.append(String.format("%02X ", bytes[offset + i]));
        }
        return sb.toString().trim();
    }

    private static int readInt(byte[] bytes, int offset) {
        return ((bytes[offset] & 0xFF) << 24)
                | ((bytes[offset + 1] & 0xFF) << 16)
                | ((bytes[offset + 2] & 0xFF) << 8)
                | (bytes[offset + 3] & 0xFF);
    }

    private static String getCommandString(byte cmd) {
        switch (cmd) {
            case 1: return "LOGIN_REQUEST (登录请求)";
            case 2: return "LOGIN_RESPONSE (登录响应)";
            case 3: return "CHAT_MESSAGE (单聊消息)";
            case 4: return "ADD_FRIEND_REQUEST (添加好友请求)";
            case 5: return "ADD_FRIEND_RESPONSE (添加好友响应)";
            case 6: return "CREATE_GROUP_REQUEST (创建群聊请求)";
            case 7: return "CREATE_GROUP_RESPONSE (创建群聊响应)";
            case 8: return "GROUP_CHAT_MESSAGE (群聊消息)";
            default: return "UNKNOWN (未知)";
        }
    }

    private static String getSerializerString(byte serializer) {
        switch (serializer) {
            case 1: return "JSON (Json 序列化)";
            case 2: return "KRYO (Kryo 序列化)";
            case 3: return "PROTOBUF (Protobuf 序列化)";
            default: return "UNKNOWN (未知)";
        }
    }
}
