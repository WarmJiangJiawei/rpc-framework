package org.ginger.message;

/**
 * RPC 消息类型
 *
 * @author ginger
 */
public class RpcMessageType {
    /**
     * 请求消息
     */
    public static final byte REQUEST = 1;

    /**
     * 响应消息
     */
    public static final byte RESPONSE = 2;

    /**
     * 心跳请求 (Ping)
     */
    public static final byte HEARTBEAT_REQUEST = 3;

    /**
     * 心跳响应 (Pong)
     */
    public static final byte HEARTBEAT_RESPONSE = 4;
}
