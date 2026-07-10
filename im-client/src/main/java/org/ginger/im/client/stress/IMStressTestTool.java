package org.ginger.im.client.stress;

import io.netty.bootstrap.Bootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import org.ginger.im.common.codec.IMPacketDecoder;
import org.ginger.im.common.codec.IMPacketEncoder;
import org.ginger.im.common.model.ChatMessage;
import org.ginger.im.common.model.LoginRequest;
import org.ginger.im.common.protocol.Packet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 分布式 IM 系统高性能压力测试工具 (基于 Netty NIO 共享线程池)
 * 用于模拟高并发在线用户、消息吞吐及投递时延统计，为学术论文的性能测试章节提供数据支撑。
 *
 * @author ginger
 */
public class IMStressTestTool {
    private static final Logger log = LoggerFactory.getLogger(IMStressTestTool.class);

    // 压测参数配置
    private static final String HOST = "127.0.0.1";
    private static final int PORT = 9001; // Netty TCP 网关端口
    private static final int CONCURRENT_USERS = 200; // 模拟并发虚拟用户数
    private static final int SEND_INTERVAL_MS = 2000; // 每个用户发送消息的时间间隔 (ms)

    // 性能度量指标
    private static final AtomicLong totalSent = new AtomicLong(0);
    private static final AtomicLong totalReceived = new AtomicLong(0);
    private static final AtomicLong totalLatencyMs = new AtomicLong(0);
    private static final AtomicLong maxLatencyMs = new AtomicLong(0);

    private static final List<Channel> clientChannels = new ArrayList<>();
    private static final Random random = new Random();

    public static void main(String[] args) throws Exception {
        log.info("=================================================");
        log.info("  IM Stress Test Tool Starting...");
        log.info("  Target Host: {}:{}", HOST, PORT);
        log.info("  Concurrent Users: {}", CONCURRENT_USERS);
        log.info("  Message Interval: {} ms", SEND_INTERVAL_MS);
        log.info("=================================================");

        // 1. 创建共享的 Netty NIO 线程池，避免线程资源枯竭
        EventLoopGroup group = new NioEventLoopGroup(4);
        Bootstrap bootstrap = new Bootstrap();
        bootstrap.group(group)
                .channel(NioSocketChannel.class)
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 5000)
                .handler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) {
                        ChannelPipeline pipeline = ch.pipeline();
                        pipeline.addLast(new IMPacketDecoder());
                        pipeline.addLast(new IMPacketEncoder());
                        pipeline.addLast(new StressClientHandler());
                    }
                });

        // 2. 批量建立长连接并进行登录握手
        log.info("Connecting & logging in {} virtual clients...", CONCURRENT_USERS);
        for (int i = 1; i <= CONCURRENT_USERS; i++) {
            final String userId = "stress_user_" + i;
            try {
                ChannelFuture future = bootstrap.connect(HOST, PORT);
                // 监听连接建立成功事件
                future.addListener((ChannelFutureListener) f -> {
                    if (f.isSuccess()) {
                        Channel channel = f.channel();
                        // 登录包发送
                        LoginRequest loginReq = LoginRequest.builder()
                                .userId(userId)
                                .username(userId)
                                .build();
                        loginReq.setSerializerCode((byte) 2); // Kryo
                        channel.writeAndFlush(loginReq);
                        
                        synchronized (clientChannels) {
                            clientChannels.add(channel);
                        }
                    }
                });
                // 稍微平滑建连，避免瞬时网络轰鸣
                Thread.sleep(10);
            } catch (Exception e) {
                log.error("Failed to connect virtual user: {}", userId, e);
            }
        }

        // 等待所有连接初始化完毕
        Thread.sleep(3000);
        log.info("Initialization finished. Active connections: {}", clientChannels.size());

        // 3. 启动定时任务：定时向随机好友发送压测文本，携带时间戳进行时延计算
        ScheduledExecutorService executor = Executors.newScheduledThreadPool(2);
        executor.scheduleAtFixedRate(() -> {
            synchronized (clientChannels) {
                if (clientChannels.isEmpty()) return;
                
                for (int i = 0; i < clientChannels.size(); i++) {
                    Channel fromChannel = clientChannels.get(i);
                    if (!fromChannel.isActive()) continue;

                    // 随机选择另一个在线用户作为接收方
                    int targetIdx = random.nextInt(clientChannels.size());
                    if (targetIdx == i) {
                        targetIdx = (targetIdx + 1) % clientChannels.size();
                    }
                    
                    String toUserId = "stress_user_" + (targetIdx + 1);
                    long sendTime = System.currentTimeMillis();
                    
                    // 构造携带毫秒时间戳的压测报文
                    String payload = "[" + sendTime + "] Stress Test Message from node";
                    ChatMessage chatMsg = ChatMessage.builder()
                            .fromUserId("stress_user_" + (i + 1))
                            .toUserId(toUserId)
                            .message(payload)
                            .msgType(0) // Text
                            .build();
                    chatMsg.setSerializerCode((byte) 2); // Kryo
                    
                    fromChannel.writeAndFlush(chatMsg);
                    totalSent.incrementAndGet();
                }
            }
        }, 1000, SEND_INTERVAL_MS, TimeUnit.MILLISECONDS);

        // 4. 启动定时报表打印线程：每 5 秒输出一次 TPS 吞吐率及平均/最大时延
        executor.scheduleAtFixedRate(() -> {
            long sent = totalSent.get();
            long received = totalReceived.getAndSet(0); // 每次获取后清空，以计算每5秒的滑动TPS
            long totalLat = totalLatencyMs.getAndSet(0);
            long maxLat = maxLatencyMs.getAndSet(0);
            
            double tps = received / 5.0;
            double avgLatency = received == 0 ? 0 : (double) totalLat / received;

            log.info("-------------------- [压测实时报告] --------------------");
            log.info("  在线虚拟连接数 (Connections): {}", clientChannels.size());
            log.info("  消息发送累计量 (Sent Total): {}", sent);
            log.info("  滑动窗口消息吞吐量 (Received 5s): {}", received);
            log.info("  瞬时消息吞吐率 (Throughput TPS): {} msg/sec", String.format("%.2f", tps));
            log.info("  消息平均传输时延 (Average Latency): {} ms", String.format("%.2f", avgLatency));
            log.info("  消息最大传输时延 (Max Latency): {} ms", maxLat);
            log.info("-------------------------------------------------------");
        }, 5000, 5000, TimeUnit.MILLISECONDS);
    }

    /**
     * 压测客户端 Netty 入站处理器：拦截接收到的消息并核算投递时延
     */
    private static class StressClientHandler extends SimpleChannelInboundHandler<Packet> {
        @Override
        protected void channelRead0(ChannelHandlerContext ctx, Packet msg) {
            if (msg instanceof ChatMessage) {
                ChatMessage chat = (ChatMessage) msg;
                String content = chat.getMessage();
                
                // 解析报文中的时间戳，核算经过多节点中转的单向投递时延
                if (content != null && content.startsWith("[")) {
                    int closeBracketIdx = content.indexOf("]");
                    if (closeBracketIdx > 1) {
                        try {
                            long sendTime = Long.parseLong(content.substring(1, closeBracketIdx));
                            long latency = System.currentTimeMillis() - sendTime;
                            
                            // 更新时延计量指标
                            totalReceived.incrementAndGet();
                            totalLatencyMs.addAndGet(latency);
                            
                            long currentMax = maxLatencyMs.get();
                            if (latency > currentMax) {
                                maxLatencyMs.compareAndSet(currentMax, latency);
                            }
                        } catch (NumberFormatException ignored) {
                        }
                    }
                }
            }
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            ctx.close();
        }
    }
}
