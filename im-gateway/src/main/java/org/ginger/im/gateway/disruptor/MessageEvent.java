package org.ginger.im.gateway.disruptor;

import io.netty.channel.ChannelHandlerContext;
import lombok.Data;

/**
 * LMAX Disruptor 环形队列事件载体
 * 封装在 RingBuffer 中流转的数据对象，避免频繁创建销毁以减轻 GC 压力
 *
 * @author ginger
 */
@Data
public class MessageEvent {
    // Netty Channel 上下文，用于向客户端回写数据
    private ChannelHandlerContext ctx;
    
    // 接收到的原始协议报文消息体
    private String payload;
}
