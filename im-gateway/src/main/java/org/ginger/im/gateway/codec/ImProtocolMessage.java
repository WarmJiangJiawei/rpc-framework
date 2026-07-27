package org.ginger.im.gateway.codec;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 自定义 TCP 二进制协议消息实体
 *
 * @author ginger
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ImProtocolMessage {

    // 魔数 (4 bytes)
    private int magicNumber;

    // 版本号 (1 byte)
    private byte version;

    // 指令码 (1 byte)
    private byte command;

    // 负载长度 (4 bytes)
    private int length;

    // 实际载荷数据 (N bytes)
    private byte[] payload;
}
