package org.ginger.im.gateway.session;

import io.netty.channel.Channel;
import lombok.extern.slf4j.Slf4j;

import java.util.concurrent.ConcurrentHashMap;

/**
 * 线程安全的本地长连接会话管理器
 * 负责维护当前网关节点所有在线的客户端信道与用户映射关系
 *
 * @author ginger
 */
@Slf4j
public class LocalSessionManager {

    private static final LocalSessionManager INSTANCE = new LocalSessionManager();
    
    // 映射关系：UserId -> Netty Channel
    private final ConcurrentHashMap<String, Channel> sessionMap = new ConcurrentHashMap<>();

    private LocalSessionManager() {}

    public static LocalSessionManager getInstance() {
        return INSTANCE;
    }

    /**
     * 注册用户会话上线
     */
    public void registerSession(String userId, Channel channel) {
        if (userId == null || channel == null) return;
        
        Channel oldChannel = sessionMap.put(userId, channel);
        if (oldChannel != null && oldChannel != channel) {
            log.info("[SessionManager] User [{}] logged in from a new connection. Closing old connection.", userId);
            oldChannel.close(); // 踢掉旧连接，确保单点登录或连接独占性
        }
        
        // 绑定在线路由 (52025 端口)
        org.ginger.im.gateway.route.RedisRouteManager.getInstance().registerUserRoute(userId, 52025);

        log.info("[SessionManager] User [{}] registered on local session mapping. Total local online users: {}", 
                userId, sessionMap.size());
    }

    /**
     * 注销用户会话下线
     */
    public void unregisterSession(String userId) {
        if (userId == null) return;
        
        Channel channel = sessionMap.remove(userId);
        if (channel != null) {
            org.ginger.im.gateway.route.RedisRouteManager.getInstance().removeUserRoute(userId);
            log.info("[SessionManager] User [{}] unregistered from local session mapping. Remaining local online: {}", 
                    userId, sessionMap.size());
        }
    }

    /**
     * 管理员/合规系统强行踢用户下线 (发送 CMD 0x98 强制下线协议帧)
     */
    public boolean kickUserLocally(String userId, String reason) {
        if (userId == null) return false;
        Channel channel = sessionMap.get(userId);
        if (channel != null && channel.isActive()) {
            try {
                String cleanReason = (reason != null && !reason.trim().isEmpty()) ? reason.trim() : "违反企业合规协议";
                String kickJson = "{\"type\":\"KICK_OUT\",\"reason\":\"" + cleanReason + "\"}";
                byte[] payloadBytes = kickJson.getBytes(java.nio.charset.StandardCharsets.UTF_8);
                
                org.ginger.im.gateway.codec.ImProtocolMessage kickMsg = org.ginger.im.gateway.codec.ImProtocolMessage.builder()
                        .magicNumber(0xCAFEBABE)
                        .version((byte) 1)
                        .command((byte) 0x98) // 0x98 代表管理员强制下线指令包
                        .length(payloadBytes.length)
                        .payload(payloadBytes)
                        .build();

                channel.writeAndFlush(kickMsg).addListener(future -> {
                    channel.close();
                });
                log.warn("[SessionManager] FORCED KICKOUT: User [{}] kicked out! Reason: {}", userId, cleanReason);
                unregisterSession(userId);
                return true;
            } catch (Exception e) {
                log.error("[SessionManager] Error kicking user: {}", userId, e);
            }
        }
        return false;
    }

    /**
     * 基于 Channel 反向查找并注销用户会话（用于连接异常断开时的清理）
     */
    public void unregisterSession(Channel channel) {
        if (channel == null) return;
        
        // 查找属于此 Channel 的用户并移除
        sessionMap.entrySet().removeIf(entry -> {
            if (entry.getValue() == channel) {
                log.info("[SessionManager] Reverse mapping: User [{}] unregistered by channel close event.", entry.getKey());
                return true;
            }
            return false;
        });
    }

    /**
     * 获取本地在线用户的 Netty 信道
     */
    public Channel getChannel(String userId) {
        if (userId == null) return null;
        return sessionMap.get(userId);
    }

    /**
     * 判断用户是否在当前网关节点上线
     */
    public boolean isOnlineLocally(String userId) {
        if (userId == null) return false;
        Channel ch = sessionMap.get(userId);
        return ch != null && ch.isActive();
    }

    /**
     * 获取当前节点本地在线人数
     */
    public int getLocalOnlineCount() {
        return sessionMap.size();
    }
}
