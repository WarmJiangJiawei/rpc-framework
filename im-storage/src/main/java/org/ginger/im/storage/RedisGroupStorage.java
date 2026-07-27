package org.ginger.im.storage;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Redis 群组关系热仓
 * 维护群成员关联关系（Set：im:group:{groupId}:members）
 *
 * @author ginger
 */
@Slf4j
@Service
public class RedisGroupStorage {

    @Autowired(required = false)
    private StringRedisTemplate stringRedisTemplate;

    private static final String GROUP_KEY_PREFIX = "im:group:";

    /**
     * 创建或添加群成员
     */
    public boolean addMembers(String groupId, String... userIds) {
        if (groupId == null || userIds == null || userIds.length == 0) {
            return false;
        }

        try {
            String redisKey = GROUP_KEY_PREFIX + groupId + ":members";
            if (stringRedisTemplate != null) {
                stringRedisTemplate.opsForSet().add(redisKey, userIds);
                stringRedisTemplate.expire(redisKey, 30, TimeUnit.DAYS);
            }
            log.info("Added {} members to group [{}]", userIds.length, groupId);
            return true;
        } catch (Exception e) {
            log.error("Failed to add members to group [{}]", groupId, e);
            return false;
        }
    }

    /**
     * 移除群成员
     */
    public boolean removeMembers(String groupId, String... userIds) {
        if (groupId == null || userIds == null || userIds.length == 0) {
            return false;
        }

        try {
            String redisKey = GROUP_KEY_PREFIX + groupId + ":members";
            if (stringRedisTemplate != null) {
                stringRedisTemplate.opsForSet().remove(redisKey, (Object[]) userIds);
            }
            log.info("Removed members from group [{}]", groupId);
            return true;
        } catch (Exception e) {
            log.error("Failed to remove members from group [{}]", groupId, e);
            return false;
        }
    }

    /**
     * 获取指定群组的所有成员列表
     */
    public Set<String> getGroupMembers(String groupId) {
        if (groupId == null) {
            return Collections.emptySet();
        }

        try {
            String redisKey = GROUP_KEY_PREFIX + groupId + ":members";
            if (stringRedisTemplate != null) {
                Set<String> members = stringRedisTemplate.opsForSet().members(redisKey);
                if (members != null && !members.isEmpty()) {
                    return members;
                }
            }
        } catch (Exception e) {
            log.error("Failed to fetch group members for [{}]", groupId, e);
        }
        return Collections.emptySet();
    }
}
