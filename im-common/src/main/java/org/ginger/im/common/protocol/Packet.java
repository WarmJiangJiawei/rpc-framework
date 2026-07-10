package org.ginger.im.common.protocol;

import lombok.Data;

import java.io.Serializable;

/**
 * IM 协议消息包基类
 *
 * @author ginger
 */
@Data
public abstract class Packet implements Serializable {
    private static final long serialVersionUID = 1L;

    /**
     * 魔数 (4 字节)
     */
    private byte[] magicNumber = {(byte) 'g', (byte) 'i', (byte) 'm', (byte) 'c'};

    /**
     * 协议版本号 (1 字节)
     */
    private byte version = 1;

    /**
     * 序列化算法标识 (1 字节)
     */
    private byte serializerCode;

    /**
     * 获取命令标识 (子类实现)
     *
     * @return 命令字节
     */
    public abstract byte getCommand();
}
