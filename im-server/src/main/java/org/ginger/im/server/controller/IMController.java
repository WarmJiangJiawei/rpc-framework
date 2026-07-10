package org.ginger.im.server.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.ginger.im.common.model.*;
import org.ginger.im.db.entity.*;
import org.ginger.im.db.mapper.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.ginger.im.server.session.LocalSessionManager;
import org.ginger.im.server.session.RedisSessionRouter;

import java.util.*;

/**
 * Spring MVC 业务控制器：提供标准的 RESTful 登录和注册 HTTP 接口
 * 跑在默认端口 8080，支持 CORS 跨域请求
 *
 * @author ginger
 */
@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "*", allowedHeaders = "*", methods = {RequestMethod.GET, RequestMethod.POST, RequestMethod.OPTIONS})
public class IMController {
    private static final Logger log = LoggerFactory.getLogger(IMController.class);

    @Autowired
    private ImUserMapper imUserMapper;

    @Autowired
    private ImFriendMapper imFriendMapper;

    @Autowired
    private ImGroupMapper imGroupMapper;

    @Autowired
    private ImGroupMemberMapper imGroupMemberMapper;

    @PostMapping("/register")
    public Map<String, Object> register(@RequestBody RegisterRequest regReq) {
        log.info("Received Spring REST register request: user_id=[{}], username=[{}]", regReq.getUserId(), regReq.getUsername());
        Map<String, Object> respMap = new HashMap<>();
        String userId = regReq.getUserId();
        String username = regReq.getUsername();
        String password = regReq.getPassword();
        String avatar = regReq.getAvatar();

        if (userId == null || userId.trim().isEmpty() || password == null || password.trim().isEmpty()) {
            respMap.put("success", false);
            respMap.put("message", "账号ID或密码不能为空！");
            return respMap;
        }

        try {
            // 1. 数据库查重
            ImUser existUser = imUserMapper.selectById(userId);
            if (existUser != null) {
                respMap.put("success", false);
                respMap.put("message", "用户账号ID已存在！");
                return respMap;
            }

            // 2. 插入新账号
            ImUser newUser = ImUser.builder()
                    .userId(userId)
                    .username(username != null && !username.trim().isEmpty() ? username : userId)
                    .password(password)
                    .avatar(avatar != null ? avatar : "🐱")
                    .createdTime(new Date())
                    .build();
            imUserMapper.insert(newUser);

            respMap.put("success", true);
            respMap.put("message", "注册成功！");
        } catch (Exception e) {
            log.error("REST registration error", e);
            respMap.put("success", false);
            respMap.put("message", "服务器内部异常，注册失败！");
        }
        return respMap;
    }

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody LoginRequest loginReq) {
        log.info("Received Spring REST login request: user_id=[{}]", loginReq.getUserId());
        Map<String, Object> respMap = new HashMap<>();
        String userId = loginReq.getUserId();
        String password = loginReq.getPassword();

        if (userId == null || userId.trim().isEmpty() || password == null || password.trim().isEmpty()) {
            respMap.put("success", false);
            respMap.put("message", "账号ID或密码不能为空！");
            return respMap;
        }

        try {
            // 1. 查询 MySQL 比对密码
            ImUser user = imUserMapper.selectById(userId);
            if (user == null) {
                respMap.put("success", false);
                respMap.put("message", "该账号ID不存在，请先注册！");
                return respMap;
            }

            if (!user.getPassword().equals(password)) {
                respMap.put("success", false);
                respMap.put("message", "登录密码输入错误！");
                return respMap;
            }

            // 2. 认证通过，拉取好友及群聊列表以在前端初始化
            Set<String> friendIds = loadFriendsFromDb(userId);
            List<UserInfo> friendProfiles = loadFriendProfiles(userId);
            List<CreateGroupResponse> groups = loadGroupsFromDb(userId);

            respMap.put("success", true);
            respMap.put("message", "登录成功！");
            respMap.put("username", user.getUsername());
            respMap.put("avatar", user.getAvatar());
            respMap.put("signature", user.getSignature());
            respMap.put("gender", user.getGender());
            respMap.put("email", user.getEmail());
            respMap.put("mobile", user.getMobile());
            respMap.put("friends", friendIds);
            respMap.put("friendProfiles", friendProfiles);
            respMap.put("groups", groups);

        } catch (Exception e) {
            log.error("REST login error", e);
            respMap.put("success", false);
            respMap.put("message", "服务器内部异常，登录失败！");
        }
        return respMap;
    }

    private Set<String> loadFriendsFromDb(String userId) {
        Set<String> friends = new HashSet<>();
        // user_id = userId
        List<ImFriend> list1 = imFriendMapper.selectList(new QueryWrapper<ImFriend>()
                .eq("user_id", userId)
                .eq("status", 1));
        for (ImFriend f : list1) {
            friends.add(f.getFriendId());
        }
        // friend_id = userId
        List<ImFriend> list2 = imFriendMapper.selectList(new QueryWrapper<ImFriend>()
                .eq("friend_id", userId)
                .eq("status", 1));
        for (ImFriend f : list2) {
            friends.add(f.getUserId());
        }
        return friends;
    }

    private List<UserInfo> loadFriendProfiles(String userId) {
        List<UserInfo> list = new ArrayList<>();
        Set<String> friendIds = loadFriendsFromDb(userId);
        if (friendIds.isEmpty()) {
            return list;
        }
        List<ImUser> users = imUserMapper.selectList(new QueryWrapper<ImUser>()
                .in("user_id", friendIds));
        for (ImUser u : users) {
            boolean isOnline = LocalSessionManager.hasSession(u.getUserId()) || (RedisSessionRouter.getSession(u.getUserId()) != null);
            list.add(UserInfo.builder()
                    .userId(u.getUserId())
                    .username(u.getUsername())
                    .avatar(u.getAvatar())
                    .signature(u.getSignature())
                    .gender(u.getGender())
                    .email(u.getEmail())
                    .mobile(u.getMobile())
                    .online(isOnline)
                    .build());
        }
        return list;
    }

    private List<CreateGroupResponse> loadGroupsFromDb(String userId) {
        List<CreateGroupResponse> list = new ArrayList<>();
        List<ImGroupMember> members = imGroupMemberMapper.selectList(new QueryWrapper<ImGroupMember>()
                .eq("user_id", userId));
        if (members.isEmpty()) {
            return list;
        }
        List<String> groupIds = members.stream().map(ImGroupMember::getGroupId).toList();
        List<ImGroup> groups = imGroupMapper.selectList(new QueryWrapper<ImGroup>()
                .in("group_id", groupIds));

        for (ImGroup g : groups) {
            List<String> groupMembers = loadGroupMembersFromDb(g.getGroupId());
            list.add(CreateGroupResponse.builder()
                    .success(true)
                    .groupId(g.getGroupId())
                    .groupName(g.getGroupName())
                    .memberIds(groupMembers)
                    .build());
        }
        return list;
    }

    private List<String> loadGroupMembersFromDb(String groupId) {
        List<ImGroupMember> members = imGroupMemberMapper.selectList(new QueryWrapper<ImGroupMember>()
                .eq("group_id", groupId));
        return members.stream().map(ImGroupMember::getUserId).toList();
    }

    @PostMapping("/user/update")
    public Map<String, Object> updateProfile(@RequestBody UserInfo updateReq) {
        log.info("Received Spring REST update profile request: user_id=[{}]", updateReq.getUserId());
        Map<String, Object> respMap = new HashMap<>();
        String userId = updateReq.getUserId();

        if (userId == null || userId.trim().isEmpty()) {
            respMap.put("success", false);
            respMap.put("message", "用户ID不能为空！");
            return respMap;
        }

        try {
            ImUser user = imUserMapper.selectById(userId);
            if (user == null) {
                respMap.put("success", false);
                respMap.put("message", "用户不存在！");
                return respMap;
            }

            if (updateReq.getUsername() != null && !updateReq.getUsername().trim().isEmpty()) {
                user.setUsername(updateReq.getUsername());
            }
            if (updateReq.getAvatar() != null) {
                user.setAvatar(updateReq.getAvatar());
            }
            if (updateReq.getSignature() != null) {
                user.setSignature(updateReq.getSignature());
            }
            if (updateReq.getGender() != null) {
                user.setGender(updateReq.getGender());
            }
            if (updateReq.getEmail() != null) {
                user.setEmail(updateReq.getEmail());
            }
            if (updateReq.getMobile() != null) {
                user.setMobile(updateReq.getMobile());
            }

            imUserMapper.updateById(user);

            respMap.put("success", true);
            respMap.put("message", "个人资料更新成功！");
        } catch (Exception e) {
            log.error("Failed to update profile", e);
            respMap.put("success", false);
            respMap.put("message", "服务器内部异常，更新失败！");
        }
        return respMap;
    }

    @GetMapping("/user/profile")
    public Map<String, Object> getUserProfile(@RequestParam String userId) {
        Map<String, Object> respMap = new HashMap<>();
        try {
            ImUser user = imUserMapper.selectById(userId);
            if (user != null) {
                respMap.put("success", true);
                respMap.put("userId", user.getUserId());
                respMap.put("username", user.getUsername());
                respMap.put("avatar", user.getAvatar());
                respMap.put("signature", user.getSignature());
                respMap.put("gender", user.getGender());
                respMap.put("email", user.getEmail());
                respMap.put("mobile", user.getMobile());
                respMap.put("online", LocalSessionManager.hasSession(userId) || (RedisSessionRouter.getSession(userId) != null));
            } else {
                respMap.put("success", false);
                respMap.put("message", "用户不存在！");
            }
        } catch (Exception e) {
            log.error("Failed to get profile", e);
            respMap.put("success", false);
            respMap.put("message", "服务器内部异常！");
        }
        return respMap;
    }

    @PostMapping("/user/deleteFriend")
    public Map<String, Object> deleteFriend(@RequestParam String userId, @RequestParam String friendId) {
        Map<String, Object> respMap = new HashMap<>();
        try {
            // 删除数据库双向记录
            imFriendMapper.delete(new QueryWrapper<ImFriend>()
                    .eq("user_id", userId).eq("friend_id", friendId));
            imFriendMapper.delete(new QueryWrapper<ImFriend>()
                    .eq("user_id", friendId).eq("friend_id", userId));
            
            // 清理 Redis 绑定的好友集合关系
            RedisSessionRouter.removeFriend(userId, friendId);

            respMap.put("success", true);
            respMap.put("message", "删除好友成功！");
        } catch (Exception e) {
            log.error("Failed to delete friend", e);
            respMap.put("success", false);
            respMap.put("message", "服务器内部异常，删除失败！");
        }
        return respMap;
    }
}
