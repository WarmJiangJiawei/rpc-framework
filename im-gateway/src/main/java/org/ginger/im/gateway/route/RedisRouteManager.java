package org.ginger.im.gateway.route;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.lettuce.core.RedisClient;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.pubsub.RedisPubSubListener;
import io.lettuce.core.pubsub.StatefulRedisPubSubConnection;
import io.netty.channel.Channel;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.ginger.im.gateway.codec.ImProtocolMessage;
import org.ginger.im.gateway.session.LocalSessionManager;
import org.ginger.im.risk.engine.GroovyEngineManager;

/**
 * Redis Pub/Sub 网关集群路由分发与状态校验管理器
 * 支持多网关节点集群部署下，消息的跨节点路由检索、强踢切断、在线凭证校验与 Groovy 脚本热下发
 *
 * @author ginger
 */
@Slf4j
public class RedisRouteManager {

    private static final RedisRouteManager INSTANCE = new RedisRouteManager();
    private static final String ROUTE_CHANNEL = "im:routing";
    private static final String GROOVY_RELOAD_CHANNEL = "im:groovy:reload";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private RedisClient redisClient;
    private StatefulRedisPubSubConnection<String, String> pubConnection;
    private StatefulRedisPubSubConnection<String, String> subConnection;

    private RedisRouteManager() {}

    public static RedisRouteManager getInstance() {
        return INSTANCE;
    }

    /**
     * 初始化 Redis 连接并订阅路由频道与 Groovy 热重载频道
     */
    public synchronized void init() {
        if (redisClient != null) return;

        String redisHost = System.getProperty("spring.data.redis.host", "localhost");
        int redisPort = Integer.parseInt(System.getProperty("spring.data.redis.port", "6379"));
        String redisPassword = System.getProperty("spring.data.redis.password", "");

        try (java.io.InputStream in = RedisRouteManager.class.getResourceAsStream("/application.yml")) {
            if (in != null) {
                java.io.BufferedReader reader = new java.io.BufferedReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
                String line;
                while ((line = reader.readLine()) != null) {
                    line = line.trim();
                    if (line.startsWith("host:")) {
                        String rawHost = line.substring("host:".length()).trim();
                        redisHost = resolveValue(rawHost, "localhost");
                    } else if (line.startsWith("port:") && !line.startsWith("port: 8080") && !line.startsWith("port: 52025") && !line.startsWith("port: 52026")) {
                        try {
                            String rawPort = line.substring("port:".length()).trim();
                            redisPort = Integer.parseInt(resolveValue(rawPort, "6379"));
                        } catch (Exception ignored) {}
                    } else if (line.startsWith("password:")) {
                        String rawPwd = line.substring("password:".length()).trim();
                        redisPassword = resolveValue(rawPwd, "");
                    }
                }
            }
        } catch (Exception e) {
            log.debug("Failed to read application.yml for Redis config: {}", e.getMessage());
        }

        String redisUriStr = (redisPassword != null && !redisPassword.trim().isEmpty())
                ? String.format("redis://%s@%s:%d", redisPassword.trim(), redisHost, redisPort)
                : String.format("redis://%s:%d", redisHost, redisPort);

        log.info("[RouteManager] Connecting to Redis at {}:{} ...", redisHost, redisPort);

        try {
            redisClient = RedisClient.create(redisUriStr);
            pubConnection = redisClient.connectPubSub();
            subConnection = redisClient.connectPubSub();

            // 监听订阅频道收到的路由广播事件与 Groovy 热更新事件
            subConnection.addListener(new RedisPubSubListener<String, String>() {
                @Override
                public void message(String channel, String message) {
                    if (ROUTE_CHANNEL.equals(channel)) {
                        handleRouteMessage(message);
                    } else if (GROOVY_RELOAD_CHANNEL.equals(channel)) {
                        handleGroovyReloadMessage(message);
                    }
                }

                @Override
                public void message(String pattern, String channel, String message) {}
                @Override
                public void subscribed(String channel, long count) {
                    log.info("[RouteManager] Subscribed to Redis channel: {}", channel);
                }
                @Override
                public void psubscribed(String pattern, long count) {}
                @Override
                public void unsubscribed(String channel, long count) {}
                @Override
                public void punsubscribed(String pattern, long count) {}
            });

            // 异步触发订阅动作
            subConnection.async().subscribe(ROUTE_CHANNEL, GROOVY_RELOAD_CHANNEL);
            log.info("[RouteManager] Redis Route Manager & Groovy Hot Reload Listener successfully initialized on {}:{}.", redisHost, redisPort);
        } catch (Exception e) {
            log.warn("[RouteManager] Failed to connect to Redis on {}:{}. Running in standalone mode. Error: {}", redisHost, redisPort, e.getMessage());
            shutdown();
        }
    }

    /**
     * 实时校验 Redis 中是否存在该用户的真实在线凭证
     */
    public boolean isUserOnlineInRedis(String userId) {
        if (redisClient == null || userId == null || userId.isEmpty()) return true;
        try (StatefulRedisConnection<String, String> connection = redisClient.connect()) {
            String onlineVal = connection.sync().get("im:user:online:" + userId);
            if (onlineVal != null) return true;

            String tokenVal = connection.sync().get("im:token:user:" + userId);
            return tokenVal != null;
        } catch (Exception e) {
            log.warn("[RouteManager] Failed to check online status in Redis: {}", e.getMessage());
            return true;
        }
    }

    /**
     * 1. 网关节点存活心跳续约 (SET EX 30)，防止节点突发宕机后残留僵尸网关信息
     */
    public void registerGatewayHeartbeat(int port) {
        if (redisClient == null) return;
        try (StatefulRedisConnection<String, String> connection = redisClient.connect()) {
            String key = "im:gateway:127.0.0.1:" + port;
            connection.sync().setex(key, 30, String.valueOf(System.currentTimeMillis()));
        } catch (Exception e) {
            log.warn("[RouteManager] Gateway heartbeat renew failed: {}", e.getMessage());
        }
    }

    /**
     * 2. 绑定用户路由到当前网关 (SET EX 60)，心跳时自动刷新 TTL
     */
    public void registerUserRoute(String userId, int gatewayPort) {
        if (redisClient == null || userId == null) return;
        try (StatefulRedisConnection<String, String> connection = redisClient.connect()) {
            connection.sync().setex("im:route:" + userId, 60, "127.0.0.1:" + gatewayPort);
        } catch (Exception e) {
            log.warn("[RouteManager] Failed to register user route in Redis: {}", e.getMessage());
        }
    }

    /**
     * 3. 擦除指定用户的在线路由 key (脏路由防护与主动自愈)
     */
    public void removeUserRoute(String userId) {
        if (redisClient == null || userId == null) return;
        try (StatefulRedisConnection<String, String> connection = redisClient.connect()) {
            connection.sync().del("im:route:" + userId);
            log.info("[RouteManager] Active self-healing: Erased stale user route key [im:route:{}]", userId);
        } catch (Exception e) {
            log.warn("[RouteManager] Failed to remove user route in Redis: {}", e.getMessage());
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
            pubConnection.async().publish(ROUTE_CHANNEL, json);
            log.debug("[RouteManager] Published route event for target user [{}] to cluster.", targetUserId);
        } catch (Exception e) {
            log.error("[RouteManager] Failed to publish route message to Redis", e);
        }
    }

    /**
     * 接收并处理路由派发消息（含强踢关断逻辑）
     */
    private void handleRouteMessage(String json) {
        try {
            RouteMessage route = MAPPER.readValue(json, RouteMessage.class);
            String targetUserId = route.getTargetUserId();

            LocalSessionManager sessionManager = LocalSessionManager.getInstance();
            if (sessionManager.isOnlineLocally(targetUserId)) {
                Channel channel = sessionManager.getChannel(targetUserId);
                if (channel != null && channel.isActive()) {
                    ImProtocolMessage msg = ImProtocolMessage.builder()
                            .magicNumber(route.getMagicNumber())
                            .version(route.getVersion())
                            .command(route.getCommand())
                            .length(route.getPayload().length)
                            .payload(route.getPayload())
                            .build();

                    channel.writeAndFlush(msg);
                    
                    if (route.getCommand() == (byte) 0x09 || route.getCommand() == (byte) 0x98) {
                        log.info("[RouteManager] Kick command (0x{}) executed for user [{}]. Force closing Netty channel immediately!", Integer.toHexString(route.getCommand() & 0xFF), targetUserId);
                        channel.close();
                        sessionManager.unregisterSession(targetUserId);
                    } else {
                        log.info("[RouteManager] Dispatched routed message down to local channel for user: {}", targetUserId);
                    }
                }
            }
        } catch (Exception e) {
            log.error("[RouteManager] Failed to parse and route consumed event", e);
        }
    }

    /**
     * 接收并在线热重载或停用卸载 Groovy 动态风控规则脚本
     */
    private void handleGroovyReloadMessage(String json) {
        try {
            com.fasterxml.jackson.databind.JsonNode node = MAPPER.readTree(json);
            if (node.has("ruleKey")) {
                String ruleKey = node.get("ruleKey").asText();
                if (node.has("action") && "remove".equals(node.get("action").asText())) {
                    GroovyEngineManager.getInstance().removeRule(ruleKey);
                    log.info("[RouteManager] Netty Gateway removed Groovy rule [{}] via Redis Pub/Sub", ruleKey);
                    return;
                }
                if (node.has("scriptContent")) {
                    String scriptContent = node.get("scriptContent").asText();
                    boolean ok = GroovyEngineManager.getInstance().reloadRule(ruleKey, scriptContent);
                    log.info("[RouteManager] Netty Gateway hot-reloaded Groovy rule [{}] via Redis Pub/Sub: success={}", ruleKey, ok);
                }
            }
        } catch (Exception e) {
            log.error("[RouteManager] Failed to parse Groovy reload message", e);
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

    private static String resolveValue(String val, String fallback) {
        if (val == null || val.trim().isEmpty()) return fallback;
        val = val.trim().replace("\"", "").replace("'", "");
        if (val.startsWith("${") && val.endsWith("}")) {
            String inner = val.substring(2, val.length() - 1);
            if (inner.contains(":")) {
                String[] parts = inner.split(":", 2);
                String sysProp = System.getProperty(parts[0]);
                if (sysProp != null && !sysProp.trim().isEmpty()) return sysProp.trim();
                String envProp = System.getenv(parts[0]);
                if (envProp != null && !envProp.trim().isEmpty()) return envProp.trim();
                return parts[1].trim();
            }
        }
        return val;
    }

    /**
     * 内部集群广播协议封装类
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
    public static class RouteMessage {
        private String targetUserId;
        private int magicNumber;
        private byte version;
        private byte command;
        private byte[] payload;
    }
}
