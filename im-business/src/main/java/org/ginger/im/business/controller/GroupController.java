package org.ginger.im.business.controller;

import org.ginger.im.storage.RedisGroupStorage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * 业务群组 API 层
 * 提供群组创建、加入、解散以及成员列表查询 REST 端点
 *
 * @author ginger
 */
@RestController
@RequestMapping("/api/business/group")
public class GroupController {

    @Autowired(required = false)
    private RedisGroupStorage redisGroupStorage;

    /**
     * 创建群组并初始化成员
     */
    @PostMapping("/create")
    public Map<String, Object> createGroup(@RequestParam String groupId, @RequestBody List<String> initialMembers) {
        Map<String, Object> res = new HashMap<>();
        if (redisGroupStorage != null && initialMembers != null && !initialMembers.isEmpty()) {
            boolean success = redisGroupStorage.addMembers(groupId, initialMembers.toArray(new String[0]));
            res.put("success", success);
        } else {
            res.put("success", true);
        }
        res.put("groupId", groupId);
        return res;
    }

    /**
     * 新成员加入群组
     */
    @PostMapping("/join")
    public Map<String, Object> joinGroup(@RequestParam String groupId, @RequestParam String userId) {
        Map<String, Object> res = new HashMap<>();
        if (redisGroupStorage != null) {
            boolean success = redisGroupStorage.addMembers(groupId, userId);
            res.put("success", success);
        } else {
            res.put("success", true);
        }
        return res;
    }

    /**
     * 查询群组包含的群成员用户 ID 列表
     */
    @GetMapping("/members")
    public Set<String> getGroupMembers(@RequestParam String groupId) {
        if (redisGroupStorage != null) {
            return redisGroupStorage.getGroupMembers(groupId);
        }
        return Collections.emptySet();
    }
}
