package org.ginger.im.gateway.route;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.lettuce.core.RedisClient;
import io.lettuce.core.pubsub.RedisPubSubListener;
import io.lettuce.core.pubsub.StatefulRedisPubSubConnection;
import io.netty.channel.Channel;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.ginger.im.gateway.codec.ImProtocolMessage;
import org.ginger.im.gateway.session.LocalSessionManager;

/**
 * Redis Pub/Sub 网关集群路由分发管理器
 * 支持多网关节点集群部署下，消息的跨节点路由检索与精准派发
 *
 * @author ginger
 */
@Slf4j
public class RedisRouteManager {

    private static final RedisRouteManager INSTANCE = new RedisRouteManager();
    private static final String ROUTE_CHANNEL = "im:routing";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private RedisClient redisClient;
    private StatefulRedisPubSubConnection<String, String> pubConnection;
    private StatefulRedisPubSubConnection<String, String> subConnection;

    private RedisRouteManager() {}

    public static RedisRouteManager getInstance() {
        return INSTANCE;
    }

    /**
     * 初始化 Redis 连接并订阅路由频道
     */
    public synchronized void init() {
        if (redisClient != null) return;

        try {
            // 默认连接本地 Redis 端口 6379
            redisClient = RedisClient.create("redis://localhost:6379");
            pubConnection = redisClient.connectPubSub();
            subConnection = redisClient.connectPubSub();

            // 监听订阅频道收到的路由广播事件
            subConnection.addListener(new RedisPubSubListener<String, String>() {
                @Override
                public void message(String channel, String message) {
                    if (ROUTE_CHANNEL.equals(channel)) {
                        handleRouteMessage(message);
                    }
                }

                @Override
                public void message(String pattern, String channel, String message) {}
                @Override
                public void subscribed(String channel, long count) {
                    log.info("[RouteManager] Subscribed to Redis route channel: {}", channel);
                }
                @Override
                public void psubscribed(String pattern, long count) {}
                @Override
                public void unsubscribed(String channel, long count) {}
                @Override
                public void punsubscribed(String pattern, long count) {}
            });

            // 异步触发订阅动作
            subConnection.async().subscribe(ROUTE_CHANNEL);
            log.info("[RouteManager] Redis Route Manager successfully initialized.");
        } catch (Exception e) {
            log.warn("[RouteManager] Failed to connect to Redis. Cluster routing is disabled, running in standalone mode. Error: {}", e.getMessage());
            // 资源清理，防止残留半连接
            shutdown();
        }
    }

    /**
     * 发布路由广播消息到 Redis 信道中
     */
    public void publishRoute(String targetUserId, ImProtocolMessage msg) {
        if (pubConnection == null) {
            log.debug("[RouteManager] Redis client not connected, skipping cluster routing dispatch.");
            return;
        }

        try {
            RouteMessage routeMessage = new RouteMessage(
                    targetUserId,
                    msg.getMagicNumber(),
                    msg.getVersion(),
                    msg.getCommand(),
                    msg.getPayload()
            );
            String json = MAPPER.writeValueAsString(routeMessage);
            // 发布到 Redis 主题中
            pubConnection.async().publish(ROUTE_CHANNEL, json);
            log.debug("[RouteManager] Published route event for target user [{}] to cluster.", targetUserId);
        } catch (Exception e) {
            log.error("[RouteManager] Failed to publish route message to Redis", e);
        }
    }

    /**
     * 接收并处理路由派发消息
     */
    private void handleRouteMessage(String json) {
        try {
            RouteMessage route = MAPPER.readValue(json, RouteMessage.class);
            String targetUserId = route.getTargetUserId();

            // 1. 检查目标用户是否在此网关节点上建立了连接
            LocalSessionManager sessionManager = LocalSessionManager.getInstance();
            if (sessionManager.isOnlineLocally(targetUserId)) {
                Channel channel = sessionManager.getChannel(targetUserId);
                if (channel != null && channel.isActive()) {
                    // 2. 组装并派发二进制 TCP 数据帧给客户端
                    ImProtocolMessage msg = ImProtocolMessage.builder()
                            .magicNumber(route.getMagicNumber())
                            .version(route.getVersion())
                            .command(route.getCommand())
                            .length(route.getPayload().length)
                            .payload(route.getPayload())
                            .build();

                    channel.writeAndFlush(msg);
                    log.info("[RouteManager] Dispatched routed message down-to local channel for user: {}", targetUserId);
                }
            }
        } catch (Exception e) {
            log.error("[RouteManager] Failed to parse and route consumed event", e);
        }
    }

    /**
     * 优雅关闭 Redis 连接
     */
    public synchronized void shutdown() {
        log.info("[RouteManager] Shutting down Redis Route connections...");
        if (pubConnection != null) {
            try { pubConnection.close(); } catch (Exception e) {}
            pubConnection = null;
        }
        if (subConnection != null) {
            try { subConnection.close(); } catch (Exception e) {}
            subConnection = null;
        }
        if (redisClient != null) {
            try { redisClient.shutdown(); } catch (Exception e) {}
            redisClient = null;
        }
        log.info("[RouteManager] Redis Route connections shut down.");
    }

    /**
     * 内部集群广播协议封装类
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RouteMessage {
        private String targetUserId;
        private int magicNumber;
        private byte version;
        private byte command;
        private byte[] payload;
    }
}
