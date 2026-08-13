package org.ginger.im.gateway.handler;

import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import lombok.extern.slf4j.Slf4j;
import org.ginger.im.gateway.codec.ImProtocolMessage;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Netty 入站安全防刷与 IP/通道维度令牌桶限流处理器
 * 防范 DDoS 流量攻击与非正常频次发包
 *
 * @author ginger
 */
@Slf4j
@ChannelHandler.Sharable
public class RateLimitHandler extends ChannelInboundHandlerAdapter {

    private static final RateLimitHandler INSTANCE = new RateLimitHandler();
    private static final int MAX_PACKETS_PER_SECOND = 60; // 单通道每秒最大允许 60 个数据包

    private final ConcurrentHashMap<String, RateBucket> limiters = new ConcurrentHashMap<>();

    public static RateLimitHandler getInstance() {
        return INSTANCE;
    }

    private static class RateBucket {
        long lastResetTime = System.currentTimeMillis();
        AtomicInteger count = new AtomicInteger(0);
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        if (msg instanceof ImProtocolMessage) {
            String clientIp = "unknown";
            if (ctx.channel().remoteAddress() instanceof InetSocketAddress) {
                clientIp = ((InetSocketAddress) ctx.channel().remoteAddress()).getAddress().getHostAddress();
            }

            RateBucket bucket = limiters.computeIfAbsent(clientIp, k -> new RateBucket());
            long now = System.currentTimeMillis();

            synchronized (bucket) {
                if (now - bucket.lastResetTime > 1000) {
                    bucket.lastResetTime = now;
                    bucket.count.set(0);
                }
            }

            if (bucket.count.incrementAndGet() > MAX_PACKETS_PER_SECOND) {
                log.warn("[RateLimitHandler] Rate limit exceeded for IP [{}]. Dropping packet and warning client.", clientIp);
                byte[] warnMsg = "【安全警告】请求频率过高，触发系统限流拦截！".getBytes(StandardCharsets.UTF_8);
                ImProtocolMessage limitResp = ImProtocolMessage.builder()
                        .magicNumber(((ImProtocolMessage) msg).getMagicNumber())
                        .version(((ImProtocolMessage) msg).getVersion())
                        .command((byte) 0x07) // 0x07 拒绝服务
                        .length(warnMsg.length)
                        .payload(warnMsg)
                        .build();
                ctx.writeAndFlush(limitResp);
                return;
            }
        }
        super.channelRead(ctx, msg);
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        if (ctx.channel().remoteAddress() instanceof InetSocketAddress) {
            String clientIp = ((InetSocketAddress) ctx.channel().remoteAddress()).getAddress().getHostAddress();
            limiters.remove(clientIp);
        }
        super.channelInactive(ctx);
    }
}
