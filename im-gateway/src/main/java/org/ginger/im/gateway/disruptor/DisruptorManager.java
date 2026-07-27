package org.ginger.im.gateway.disruptor;

import com.lmax.disruptor.EventTranslatorTwoArg;
import com.lmax.disruptor.RingBuffer;
import com.lmax.disruptor.YieldingWaitStrategy;
import com.lmax.disruptor.dsl.Disruptor;
import com.lmax.disruptor.dsl.ProducerType;
import io.netty.channel.ChannelHandlerContext;
import lombok.extern.slf4j.Slf4j;

import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

/**
 * LMAX Disruptor 无锁环形队列管理器
 * 负责队列生命周期管理、RingBuffer 初始化以及无锁发布操作
 *
 * @author ginger
 */
@Slf4j
public class DisruptorManager {

    private static Disruptor<MessageEvent> disruptor;
    private static RingBuffer<MessageEvent> ringBuffer;
    
    // 环形队列的容量（必须是 2 的幂次方以加速索引定位）
    private static final int BUFFER_SIZE = 1024 * 64;

    // 采用 EventTranslator 避免在 publish 过程中创建临时对象，利用 CAS 实现发布层面的完全无锁化
    private static final EventTranslatorTwoArg<MessageEvent, ChannelHandlerContext, String> TRANSLATOR =
            (event, sequence, ctx, payload) -> {
                event.setCtx(ctx);
                event.setPayload(payload);
            };

    /**
     * 初始化配置并启动 Disruptor 环形无锁缓冲队列
     */
    public static synchronized void init() {
        if (disruptor != null) {
            return;
        }

        ThreadFactory threadFactory = Executors.defaultThreadFactory();
        MessageEventFactory eventFactory = new MessageEventFactory();

        // 1. 创建 Disruptor 容器
        // MULTI 表示支持多个 Netty I/O 线程并发写入。
        // YieldingWaitStrategy 提供极低延迟的等待策略，在 CPU 空闲时主动让出时间片，兼顾吞吐与延迟。
        disruptor = new Disruptor<>(
                eventFactory,
                BUFFER_SIZE,
                threadFactory,
                ProducerType.MULTI,
                new YieldingWaitStrategy()
        );

        // 2. 绑定消费者处理器（单消费者链，可在此处扩展多级消费架构）
        disruptor.handleEventsWith(new MessageEventHandler());

        // 3. 启动 Disruptor，此时会按照 BUFFER_SIZE 预先填充分配整个 RingBuffer
        disruptor.start();
        ringBuffer = disruptor.getRingBuffer();
        log.info("LMAX Disruptor Manager started. RingBuffer allocated size: {}", BUFFER_SIZE);
    }

    /**
     * 向 RingBuffer 快速发布接收到的消息
     * 完全基于 CAS 操作，无锁竞争，吞吐性能比普通 BlockingQueue 有数量级提升
     */
    public static void publish(ChannelHandlerContext ctx, String msg) {
        if (ringBuffer == null) {
            log.error("Disruptor Manager has not been initialized yet!");
            return;
        }
        // 调用 EventTranslator 将参数安全赋给分配的事件槽中，随后触发消费
        ringBuffer.publishEvent(TRANSLATOR, ctx, msg);
    }

    /**
     * 优雅回收队列占用的相关资源
     */
    public static synchronized void shutdown() {
        if (disruptor != null) {
            disruptor.shutdown();
            disruptor = null;
            ringBuffer = null;
            log.info("LMAX Disruptor Manager has been shut down gracefully.");
        }
    }
}
