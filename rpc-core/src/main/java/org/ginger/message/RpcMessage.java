package org.ginger.message;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * RPC 消息帧，包含报文头 (Header) 与报文体 (Body)
 *
 * @author ginger
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class RpcMessage {

    /**
     * 消息头
     */
    private RpcHeader header;

    /**
     * 消息体 (可以是 RpcRequest, RpcResponse, 或者心跳字符串)
     */
    private Object body;

    /**
     * 协议头结构
     */
    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    public static class RpcHeader {
        /**
         * 魔数 (4 字节)
         */
        private byte[] magicNumber;

        /**
         * 协议版本 (1 字节)
         */
        private byte version;

        /**
         * 消息类型 (1 字节)
         */
        private byte messageType;

        /**
         * 序列化/反序列化算法标识 (1 字节)
         */
        private byte codec;

        /**
         * 填充字段，用于 8 字节头部对齐 (1 字节)
         */
        private byte padding;

        /**
         * 整个报文的总长度 (4 字节，包含 Header + Body)
         */
        private int fullLength;

        /**
         * 保留字段，用于未来扩展 (4 字节)
         */
        private int reserved;

        /**
         * 请求 ID (8 字节)
         */
        private long requestId;
    }
}
