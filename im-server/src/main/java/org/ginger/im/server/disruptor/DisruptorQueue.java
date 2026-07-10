package org.ginger.im.server.disruptor;

import com.lmax.disruptor.BlockingWaitStrategy;
import com.lmax.disruptor.RingBuffer;
import com.lmax.disruptor.dsl.Disruptor;
import com.lmax.disruptor.dsl.ProducerType;
import io.netty.channel.ChannelHandlerContext;
import org.ginger.im.common.protocol.Packet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ThreadFactory;

/**
 * Disruptor 无锁队列核心封装管理器
 *
 * @author ginger
 */
public class DisruptorQueue {
    private static final Logger log = LoggerFactory.getLogger(DisruptorQueue.class);

    private Disruptor<MessageEvent> disruptor;
    private RingBuffer<MessageEvent> ringBuffer;

    public DisruptorQueue(String localServerRpcAddress, int ringBufferSize, int workerCount) {
        ThreadFactory threadFactory = r -> new Thread(r, "im-disruptor-pool-" + r.hashCode());
        MessageEventFactory factory = new MessageEventFactory();

        // 1. 初始化 Disruptor 实例
        // 使用 ProducerType.MULTI，支持 Netty 的多个 EventLoop 线程并发投递消息
        this.disruptor = new Disruptor<>(
                factory,
                ringBufferSize,
                threadFactory,
                ProducerType.MULTI,
                new BlockingWaitStrategy()
        );

        // 2. 配置多消费者线程组并发分流消费
        MessageEventHandler[] handlers = new MessageEventHandler[workerCount];
        for (int i = 0; i < workerCount; i++) {
            handlers[i] = new MessageEventHandler(localServerRpcAddress);
        }
        disruptor.handleEventsWithWorkerPool(handlers);

        // 3. 启动并开始监听投递事件
        this.ringBuffer = disruptor.start();
        log.info("Disruptor Queue started: ringBufferSize [{}], workers [{}]", ringBufferSize, workerCount);
    }

    /**
     * 将消息包异步推入 RingBuffer 队列中
     *
     * @param packet 解码出的 Packet 消息实体
     * @param ctx    Netty 通道上下文
     */
    public void publish(Packet packet, ChannelHandlerContext ctx) {
        long sequence = ringBuffer.next(); // 获取下一个可用的位置索引
        try {
            MessageEvent event = ringBuffer.get(sequence);
            event.setPacket(packet);
            event.setCtx(ctx);
        } finally {
            ringBuffer.publish(sequence); // 提交并唤醒消费线程
        }
    }

    /**
     * 优雅关闭队列
     */
    public void shutdown() {
        if (disruptor != null) {
            disruptor.shutdown();
            log.info("Disruptor Queue shut down successfully.");
        }
    }
}
