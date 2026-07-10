package org.ginger.im.server.session;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPool;
import redis.clients.jedis.JedisPoolConfig;

/**
 * 分布式用户会话路由管理器 (基于 Redis)
 *
 * @author ginger
 */
public class RedisSessionRouter {
    private static final Logger log = LoggerFactory.getLogger(RedisSessionRouter.class);

    private static JedisPool jedisPool;
    private static final String SESSION_KEY_PREFIX = "im:session:";

    /**
     * 初始化 Jedis 连接池
     */
    public static void init(String redisHost, int redisPort) {
        if (jedisPool != null) {
            return;
        }
        synchronized (RedisSessionRouter.class) {
            if (jedisPool == null) {
                JedisPoolConfig poolConfig = new JedisPoolConfig();
                poolConfig.setMaxTotal(30);
                poolConfig.setMaxIdle(10);
                poolConfig.setMinIdle(2);
                jedisPool = new JedisPool(poolConfig, redisHost, redisPort);
                log.info("JedisPool initialized successfully connecting to [{}:{}]", redisHost, redisPort);
            }
        }
    }

    /**
     * 在 Redis 注册全局在线路由关系：用户 ID -> 连接网关节点的 RPC 通信地址
     */
    public static void bindSession(String userId, String serverRpcAddress) {
        try (Jedis jedis = jedisPool.getResource()) {
            jedis.set(SESSION_KEY_PREFIX + userId, serverRpcAddress);
            log.info("Registered session in Redis: [{}] -> [{}]", userId, serverRpcAddress);
        } catch (Exception e) {
            log.error("Failed to bind session in Redis for user: [{}]", userId, e);
        }
    }

    /**
     * 注销用户在 Redis 中的全局在线路由
     */
    public static void unbindSession(String userId) {
        try (Jedis jedis = jedisPool.getResource()) {
            jedis.del(SESSION_KEY_PREFIX + userId);
            log.info("Deleted session in Redis for user: [{}]", userId);
        } catch (Exception e) {
            log.error("Failed to unbind session in Redis for user: [{}]", userId, e);
        }
    }

    /**
     * 获取目标在线用户当前所在的网关节点的 RPC 通信地址
     */
    public static String getSession(String userId) {
        try (Jedis jedis = jedisPool.getResource()) {
            return jedis.get(SESSION_KEY_PREFIX + userId);
        } catch (Exception e) {
            log.error("Failed to query session in Redis for user: [{}]", userId, e);
            return null;
        }
    }

    /**
     * 添加双向好友关系，保存在 Redis Set 中
     */
    public static java.util.Set<String> addFriend(String userId, String friendId) {
        try (Jedis jedis = jedisPool.getResource()) {
            jedis.sadd("im:friends:" + userId, friendId);
            jedis.sadd("im:friends:" + friendId, userId);
            log.info("Add friend in Redis: [{}] <-> [{}]", userId, friendId);
            return jedis.smembers("im:friends:" + userId);
        } catch (Exception e) {
            log.error("Failed to add friend in Redis for user: [{}] -> [{}]", userId, friendId, e);
            return java.util.Collections.emptySet();
        }
    }

    /**
     * 删除双向好友关系，从 Redis Set 中移除
     */
    public static void removeFriend(String userId, String friendId) {
        try (Jedis jedis = jedisPool.getResource()) {
            jedis.srem("im:friends:" + userId, friendId);
            jedis.srem("im:friends:" + friendId, userId);
            log.info("Removed friend in Redis: [{}] <-> [{}]", userId, friendId);
        } catch (Exception e) {
            log.error("Failed to remove friend in Redis for user: [{}] <-> [{}]", userId, friendId, e);
        }
    }

    /**
     * 获取好友列表
     */
    public static java.util.Set<String> getFriends(String userId) {
        try (Jedis jedis = jedisPool.getResource()) {
            return jedis.smembers("im:friends:" + userId);
        } catch (Exception e) {
            log.error("Failed to get friends list from Redis for user: [{}]", userId, e);
            return java.util.Collections.emptySet();
        }
    }

    /**
     * 创建群聊，群成员保存在 Redis Set，群名称保存在 String
     */
    public static void createGroup(String groupId, String groupName, java.util.List<String> memberIds) {
        try (Jedis jedis = jedisPool.getResource()) {
            jedis.set("im:group:name:" + groupId, groupName);
            if (memberIds != null && !memberIds.isEmpty()) {
                jedis.sadd("im:group:members:" + groupId, memberIds.toArray(new String[0]));
            }
            log.info("Created group in Redis: [{}] name: [{}], members: {}", groupId, groupName, memberIds);
        } catch (Exception e) {
            log.error("Failed to create group in Redis for group: [{}]", groupId, e);
        }
    }

    /**
     * 获取群名称
     */
    public static String getGroupName(String groupId) {
        try (Jedis jedis = jedisPool.getResource()) {
            return jedis.get("im:group:name:" + groupId);
        } catch (Exception e) {
            log.error("Failed to query group name in Redis: [{}]", groupId, e);
            return null;
        }
    }

    /**
     * 获取群聊成员列表
     */
    public static java.util.Set<String> getGroupMembers(String groupId) {
        try (Jedis jedis = jedisPool.getResource()) {
            return jedis.smembers("im:group:members:" + groupId);
        } catch (Exception e) {
            log.error("Failed to query group members in Redis: [{}]", groupId, e);
            return java.util.Collections.emptySet();
        }
    }
}
