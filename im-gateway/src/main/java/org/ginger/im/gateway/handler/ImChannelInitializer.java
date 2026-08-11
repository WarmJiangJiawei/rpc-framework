package org.ginger.im.gateway.handler;

import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.socket.SocketChannel;
import org.ginger.im.gateway.codec.ImMessageDecoder;
import org.ginger.im.gateway.codec.ImMessageEncoder;

/**
 * TCP 自定义二进制协议 Channel 流水线管道初始化器
 * 负责组装入站解码、出站编码和核心业务处理器
 *
 * @author ginger
 */
public class ImChannelInitializer extends ChannelInitializer<SocketChannel> {

    @Override
    protected void initChannel(SocketChannel ch) throws Exception {
        ChannelPipeline pipeline = ch.pipeline();

        // 0. 空闲心跳检测处理器（入站读超时时间设为 180s）
        pipeline.addLast("idle-state-handler", new io.netty.handler.timeout.IdleStateHandler(180, 0, 0));
        pipeline.addLast("heartbeat-handler", new HeartbeatHandler());

        // 1. 出站编码处理器：序列化出站的 ImProtocolMessage 消息为字节流
        pipeline.addLast("message-encoder", new ImMessageEncoder());

        // 2. 入站解码及防粘包切包处理器：切出完整二进制帧，校验魔数并生成入站实体对象
        pipeline.addLast("message-decoder", new ImMessageDecoder());

        // 3. 入站安全防刷限流处理器：IP/通道维度速率拦截
        pipeline.addLast("rate-limit-handler", RateLimitHandler.getInstance());

        // 4. 核心业务处理分配器：完成业务分发和 Disruptor 队列的推送
        pipeline.addLast("server-handler", new ImServerHandler());
    }
}
