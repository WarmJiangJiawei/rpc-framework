package org.ginger.im.gateway.disruptor;

import com.lmax.disruptor.EventFactory;

/**
 * MessageEvent 的事件工厂类
 * 用于在 RingBuffer 初始化时预先分配好 MessageEvent 实例的内存空间
 *
 * @author ginger
 */
public class MessageEventFactory implements EventFactory<MessageEvent> {

    @Override
    public MessageEvent newInstance() {
        return new MessageEvent();
    }
}
