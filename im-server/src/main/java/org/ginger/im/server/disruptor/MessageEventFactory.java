package org.ginger.im.server.disruptor;

import com.lmax.disruptor.EventFactory;

/**
 * Disruptor 事件工厂类
 *
 * @author ginger
 */
public class MessageEventFactory implements EventFactory<MessageEvent> {
    @Override
    public MessageEvent newInstance() {
        return new MessageEvent();
    }
}
