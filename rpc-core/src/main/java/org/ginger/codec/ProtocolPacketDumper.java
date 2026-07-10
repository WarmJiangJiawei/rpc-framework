package org.ginger.codec;

import org.ginger.message.RpcMessage;
import org.ginger.message.RpcRequest;
import org.ginger.message.RpcResponse;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 协议二进制报文与解码内容对照打印工具
 *
 * @author ginger
 */
public class ProtocolPacketDumper {

    /**
     * 对照打印报文的二进制 Hex 内容与解码后的各字段信息
     *
     * @param bytes   报文的完整二进制字节数组
     * @param msg     解码后的 RpcMessage 对象
     * @param action  动作标识，如 "SEND" (发送) 或 "RECEIVE" (接收)
     */
    public static void dump(byte[] bytes, RpcMessage msg, String action) {
        if (bytes == null || bytes.length < 24) {
            return;
        }
        
        StringBuilder sb = new StringBuilder();
        sb.append("\n");
        sb.append("================================================================================\n");
        sb.append(String.format("  [协议报文分析仪] 动作: %s | 报文总长度: %d 字节\n", action, bytes.length));
        sb.append("================================================================================\n");
        sb.append(String.format("%-34s | %-41s\n", " 二进制报文内容 (HEX)", " 协议头部解码字段 (DECODED HEADER)"));
        sb.append("-----------------------------------+--------------------------------------------\n");

        // 1. 魔数 (0-3 字节)
        sb.append(String.format("%-34s | %-41s\n", 
                toHex(bytes, 0, 4), 
                "Magic Number : " + new String(bytes, 0, 4, StandardCharsets.UTF_8) + " (魔数识别)"));

        // 2. 版本号 (4 字节)
        sb.append(String.format("%-34s | %-41s\n", 
                toHex(bytes, 4, 1), 
                "Version      : " + bytes[4]));

        // 3. 消息类型 (5 字节)
        byte msgType = bytes[5];
        String msgTypeStr = getMsgTypeString(msgType);
        sb.append(String.format("%-34s | %-41s\n", 
                toHex(bytes, 5, 1), 
                "Msg Type     : " + msgType + " (" + msgTypeStr + ")"));

        // 4. 序列化算法 (6 字节)
        byte codec = bytes[6];
        String codecStr = getCodecString(codec);
        sb.append(String.format("%-34s | %-41s\n", 
                toHex(bytes, 6, 1), 
                "Codec        : " + codec + " (" + codecStr + ")"));

        // 5. 对齐填充 (7 字节)
        sb.append(String.format("%-34s | %-41s\n", 
                toHex(bytes, 7, 1), 
                "Padding      : " + bytes[7]));

        // 6. 报文总长度 (8-11 字节)
        int fullLength = readInt(bytes, 8);
        sb.append(String.format("%-34s | %-41s\n", 
                toHex(bytes, 8, 4), 
                "Full Length  : " + fullLength + " bytes"));

        // 7. 保留扩展字段 (12-15 字节)
        int reserved = readInt(bytes, 12);
        sb.append(String.format("%-34s | %-41s\n", 
                toHex(bytes, 12, 4), 
                "Reserved     : " + reserved));

        // 8. 请求唯一 ID (16-23 字节)
        long requestId = readLong(bytes, 16);
        sb.append(String.format("%-34s | %-41s\n", 
                toHex(bytes, 16, 8), 
                "Request ID   : " + requestId));

        sb.append("-----------------------------------+--------------------------------------------\n");
        sb.append(String.format("%-34s | %-41s\n", " 报文体二进制内容 (BODY HEX)", " 报文体解码内容 (DECODED BODY)"));
        sb.append("-----------------------------------+--------------------------------------------\n");

        // 9. 格式化 Body 部分的二进制内容 (每行展示 10 个字节)
        int bodyLength = bytes.length - 24;
        List<String> bodyHexLines = new ArrayList<>();
        if (bodyLength > 0) {
            int offset = 24;
            while (offset < bytes.length) {
                int len = Math.min(10, bytes.length - offset);
                bodyHexLines.add(toHex(bytes, offset, len));
                offset += len;
            }
        } else {
            bodyHexLines.add("(No Body Bytes - Heartbeat)");
        }

        // 10. 格式化 Body 部分的解码字段
        List<String> bodyDecodedLines = new ArrayList<>();
        Object body = msg.getBody();
        if (body == null) {
            bodyDecodedLines.add("Body: null");
        } else if (body instanceof RpcRequest) {
            RpcRequest req = (RpcRequest) body;
            bodyDecodedLines.add("Type: RpcRequest (请求体)");
            bodyDecodedLines.add("  requestId   : " + req.getRequestId());
            bodyDecodedLines.add("  interface   : " + req.getInterfaceName());
            bodyDecodedLines.add("  methodName  : " + req.getMethodName());
            bodyDecodedLines.add("  parameters  : " + java.util.Arrays.toString(req.getParameters()));
            bodyDecodedLines.add("  paramTypes  : " + java.util.Arrays.toString(req.getParamTypes()));
        } else if (body instanceof RpcResponse) {
            RpcResponse resp = (RpcResponse) body;
            bodyDecodedLines.add("Type: RpcResponse (响应体)");
            bodyDecodedLines.add("  requestId   : " + resp.getRequestId());
            bodyDecodedLines.add("  statusCode  : " + resp.getStatusCode());
            bodyDecodedLines.add("  message     : " + resp.getMessage());
            bodyDecodedLines.add("  data/result : " + resp.getData());
        } else {
            bodyDecodedLines.add("Type: " + body.getClass().getSimpleName());
            bodyDecodedLines.add("Content: " + body.toString());
        }

        // 11. 左右合并对齐输出
        int maxLines = Math.max(bodyHexLines.size(), bodyDecodedLines.size());
        for (int i = 0; i < maxLines; i++) {
            String hexLine = i < bodyHexLines.size() ? bodyHexLines.get(i) : "";
            String decodedLine = i < bodyDecodedLines.size() ? bodyDecodedLines.get(i) : "";
            sb.append(String.format("%-34s | %-41s\n", hexLine, decodedLine));
        }

        sb.append("================================================================================\n");
        // 使用标准输出直接打印在控制台，便于调试和查看直观效果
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

    private static long readLong(byte[] bytes, int offset) {
        long value = 0;
        for (int i = 0; i < 8; i++) {
            value = (value << 8) | (bytes[offset + i] & 0xFF);
        }
        return value;
    }

    private static String getMsgTypeString(byte type) {
        switch (type) {
            case 1: return "REQUEST (业务请求)";
            case 2: return "RESPONSE (业务响应)";
            case 3: return "HEARTBEAT_REQUEST (心跳请求)";
            case 4: return "HEARTBEAT_RESPONSE (心跳响应)";
            default: return "UNKNOWN (未知)";
        }
    }

    private static String getCodecString(byte codec) {
        switch (codec) {
            case 1: return "JSON (Json 序列化)";
            case 2: return "KRYO (Kryo 序列化)";
            case 3: return "PROTOBUF (Protobuf 序列化)";
            default: return "UNKNOWN (未知)";
        }
    }
}
