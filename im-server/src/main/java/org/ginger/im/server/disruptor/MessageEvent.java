package org.ginger.im.server.disruptor;

import io.netty.channel.ChannelHandlerContext;
import lombok.Data;
import org.ginger.im.common.protocol.Packet;

/**
 * Disruptor 事件对象，包装 Netty 接收到的消息包及上下文
 *
 * @author ginger
 */
@Data
public class MessageEvent {
    private Packet packet;
    private ChannelHandlerContext ctx;

    public void clear() {
        this.packet = null;
        this.ctx = null;
    }
}
