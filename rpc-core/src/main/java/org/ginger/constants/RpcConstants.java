package org.ginger.constants;

/**
 * RPC 框架常量
 *
 * @author ginger
 */
public class RpcConstants {
    /**
     * 魔数，用于协议识别 (4 字节)
     */
    public static final byte[] MAGIC_NUMBER = {(byte) 'g', (byte) 'r', (byte) 'p', (byte) 'c'};

    /**
     * 协议版本 (1 字节)
     */
    public static final byte VERSION = 1;

    /**
     * 头部固定长度 (24 字节，对齐为 8 的倍数)
     * 魔数 (4B) + 版本 (1B) + 消息类型 (1B) + 序列化类型 (1B) + 填充字段 (1B)
     * + 报文总长度 (4B) + 保留字段 (4B)
     * + 请求ID (8B)
     */
    public static final int HEADER_LENGTH = 24;

    /**
     * 最大数据帧大小 (8MB)
     */
    public static final int MAX_FRAME_LENGTH = 8 * 1024 * 1024;

    /**
     * 长度字段偏移量 (magic: 4B + version: 1B + messageType: 1B + codec: 1B + padding: 1B = 8B)
     */
    public static final int LENGTH_FIELD_OFFSET = 8;

    /**
     * 长度字段大小 (4 字节)
     */
    public static final int LENGTH_FIELD_LENGTH = 4;

    /**
     * 长度字段的补偿量：
     * LengthField 读出的值是 fullLength。
     * 从 LengthField 之后到整个报文结束的长度为 fullLength - 12 (即已读取 12 字节)。
     * 补偿量 = -12
     */
    public static final int LENGTH_ADJUSTMENT = -12;

    /**
     * 解码时跳过的字节数 (保留整个数据包便于二次解析)
     */
    public static final int INITIAL_BYTES_TO_STRIP = 0;

    /**
     * 心跳请求标识
     */
    public static final String PING = "ping";

    /**
     * 心跳响应标识
     */
    public static final String PONG = "pong";
}
