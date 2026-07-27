package org.ginger.im.gateway.codec;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import lombok.extern.slf4j.Slf4j;

/**
 * 自定义 TCP 二进制协议解码器
 * 继承自 LengthFieldBasedFrameDecoder 以解决 TCP 粘包和半包问题
 *
 * @author ginger
 */
@Slf4j
public class ImMessageDecoder extends LengthFieldBasedFrameDecoder {

    // 协议预设魔数，用于接入鉴权校验
    private static final int MAGIC_NUMBER = 0xCAFEBABE;

    /**
     * 构造函数参数计算：
     * Magic Number (4 bytes) + Version (1 byte) + Command (1 byte) = 6 bytes 前导长度
     * Body Length (4 bytes) = 长度字段本身大小
     * 因此：
     * lengthFieldOffset = 6 (长度字段偏移位置)
     * lengthFieldLength = 4 (长度字段占用 4 字节)
     * lengthAdjustment = 0 (实际负载大小不需要修正补偿)
     * initialBytesToStrip = 0 (保留完整协议头，交给解码器具体字段提取)
     */
    public ImMessageDecoder() {
        super(1048576, 6, 4, 0, 0);
    }

    @Override
    protected Object decode(ChannelHandlerContext ctx, ByteBuf in) throws Exception {
        // 1. 调用父类切包逻辑，处理半包粘包。若返回空，说明当前缓冲区字节数未满足一个完整的数据包大小
        ByteBuf frame = (ByteBuf) super.decode(ctx, in);
        if (frame == null) {
            return null;
        }

        try {
            // 2. 读取并验证魔数合法性，防止恶意攻击
            int magic = frame.readInt();
            if (magic != MAGIC_NUMBER) {
                log.warn("[Decoder] Invalid magic number detected: 0x{}. Closing channel to prevent resources exhaustion.", 
                        Integer.toHexString(magic));
                // 恶意魔数，直接中断连接，释放底层资源
                ctx.close();
                return null;
            }

            // 3. 按协议规范读取版本号、指令码和负载长度
            byte version = frame.readByte();
            byte command = frame.readByte();
            int length = frame.readInt();

            // 4. 提取实际消息负载体并构筑为 ImProtocolMessage
            byte[] payload = new byte[length];
            frame.readBytes(payload);

            return ImProtocolMessage.builder()
                    .magicNumber(magic)
                    .version(version)
                    .command(command)
                    .length(length)
                    .payload(payload)
                    .build();
        } finally {
            // 5. 必须释放切包生成的 ByteBuf 引用，避免堆外内存泄露
            frame.release();
        }
    }
}
