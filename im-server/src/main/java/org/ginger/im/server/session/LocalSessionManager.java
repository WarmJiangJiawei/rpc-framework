package org.ginger.im.server.session;

import io.netty.channel.Channel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 本地用户 Session 会话管理器，负责存储当前节点持有的 TCP 长连接
 *
 * @author ginger
 */
public class LocalSessionManager {
    private static final Logger log = LoggerFactory.getLogger(LocalSessionManager.class);

    private static final Map<String, Channel> USER_ID_TO_CHANNEL_MAP = new ConcurrentHashMap<>();
    private static final Map<Channel, String> CHANNEL_TO_USER_ID_MAP = new ConcurrentHashMap<>();

    public static void bindSession(String userId, Channel channel) {
        USER_ID_TO_CHANNEL_MAP.put(userId, channel);
        CHANNEL_TO_USER_ID_MAP.put(channel, userId);
        log.info("Successfully bound session locally: userId [{}] -> channel [{}]", userId, channel.remoteAddress());
    }

    public static void unbindSession(Channel channel) {
        String userId = CHANNEL_TO_USER_ID_MAP.remove(channel);
        if (userId != null) {
            USER_ID_TO_CHANNEL_MAP.remove(userId);
            log.info("Successfully unbound session locally for userId [{}]", userId);
        }
    }

    public static Channel getChannel(String userId) {
        return USER_ID_TO_CHANNEL_MAP.get(userId);
    }

    public static String getUserId(Channel channel) {
        return CHANNEL_TO_USER_ID_MAP.get(channel);
    }

    public static boolean hasSession(String userId) {
        return USER_ID_TO_CHANNEL_MAP.containsKey(userId);
    }
}
