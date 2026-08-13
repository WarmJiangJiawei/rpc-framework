package org.ginger.im.admin.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.ginger.im.common.util.PasswordUtils;
import org.ginger.im.storage.entity.FriendEntity;
import org.ginger.im.storage.entity.GroupEntity;
import org.ginger.im.storage.entity.GroupMemberEntity;
import org.ginger.im.storage.entity.UserEntity;
import org.ginger.im.storage.repository.FriendRepository;
import org.ginger.im.storage.repository.GroupMemberRepository;
import org.ginger.im.storage.repository.GroupRepository;
import org.ginger.im.storage.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.*;

@Slf4j
@RestController
@RequestMapping("/api/admin/im/user")
@CrossOrigin(origins = "*")
public class AdminUserController {

    @Value("${im.gateway.kick-url:http://localhost:52026/kick}")
    private String gatewayKickUrl;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private FriendRepository friendRepository;

    @Autowired
    private GroupRepository groupRepository;

    @Autowired
    private GroupMemberRepository groupMemberRepository;

    @Autowired(required = false)
    private StringRedisTemplate stringRedisTemplate;

    private static final String TOKEN_PREFIX = "im:token:";
    private static final String ONLINE_KEY_PREFIX = "im:user:online:";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * 实时多维度在线状态精准判定
     * 涵盖：1. 长连接心跳键 im:user:online:<userId>
     *       2. 用户 Token 绑定键 im:token:user:<userId>
     *       3. 会话 Token 扫描 im:token:*
     */
    private boolean checkUserOnline(String userId) {
        if (stringRedisTemplate == null) return false;
        try {
            // 1. 校验在线主凭据 im:user:online:<userId>
            Boolean hasOnlineKey = stringRedisTemplate.hasKey(ONLINE_KEY_PREFIX + userId);
            if (Boolean.TRUE.equals(hasOnlineKey)) return true;

            // 2. 校验用户登录 Token 绑定 im:token:user:<userId>
            Boolean hasUserTokenKey = stringRedisTemplate.hasKey("im:token:user:" + userId);
            if (Boolean.TRUE.equals(hasUserTokenKey)) return true;

            // 3. 扫描全量会话 Token
            Set<String> tokenKeys = stringRedisTemplate.keys(TOKEN_PREFIX + "*");
            if (tokenKeys != null && !tokenKeys.isEmpty()) {
                for (String k : tokenKeys) {
                    String val = stringRedisTemplate.opsForValue().get(k);
                    if (userId.equals(val)) return true;
                }
            }
        } catch (Exception e) {
            log.warn("Redis 在线状态查询降级: {}", e.getMessage());
        }
        return false;
    }

    /**
     * 1. IM 注册用户列表查询与搜索 (包含实时在线状态, 100% 纯 JPA)
     */
    @GetMapping("/list")
    public Map<String, Object> getImUserList(
            @RequestParam(value = "query", required = false) String query,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "20") int size) {

        Map<String, Object> response = new HashMap<>();
        try {
            PageRequest pageable = PageRequest.of(Math.max(0, page - 1), size);
            Page<UserEntity> userPage = userRepository.searchUsers(query, pageable);

            List<Map<String, Object>> userList = new ArrayList<>();

            for (UserEntity user : userPage.getContent()) {
                String uId = user.getUserId();
                long friendCount = friendRepository.findByUserId(uId).size();
                long groupCount = groupMemberRepository.findByUserId(uId).size();
                boolean isOnline = checkUserOnline(uId);

                Map<String, Object> item = new HashMap<>();
                item.put("id", user.getId());
                item.put("user_id", user.getUserId());
                item.put("nickname", user.getNickname() != null ? user.getNickname() : user.getUserId());
                item.put("avatar", user.getAvatar() != null ? user.getAvatar() : "");
                item.put("password", user.getPassword() != null ? user.getPassword() : "");
                item.put("status", user.getStatus());
                item.put("online", isOnline);
                item.put("created_time", user.getCreateTime());
                item.put("friendCount", friendCount);
                item.put("groupCount", groupCount);

                userList.add(item);
            }

            response.put("success", true);
            response.put("total", userPage.getTotalElements());
            response.put("users", userList);
            return response;

        } catch (Exception e) {
            log.error("查询 IM 用户列表异常: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "查询用户失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 2. 强行踢下线 (打断 Netty 长连接通道 + 彻底清除 Redis 在线标识与 Token)
     */
    @PostMapping("/kick-offline")
    public Map<String, Object> kickUserOffline(
            @RequestParam("userId") String userId,
            @RequestParam(value = "reason", required = false) String reason) {
        Map<String, Object> response = new HashMap<>();
        try {
            String uId = userId.trim();
            String cleanReason = (reason != null && !reason.trim().isEmpty()) ? reason.trim() : "违反企业安全合规协议，发布违规敏感信息";

            if (stringRedisTemplate != null) {
                // 1. 清理实时在线心跳键与用户绑定键
                stringRedisTemplate.delete(ONLINE_KEY_PREFIX + uId);
                stringRedisTemplate.delete("im:token:user:" + uId);
                stringRedisTemplate.delete("im:status:" + uId);

                // 2. 清理所有映射到该 userId 的会话 Token
                Set<String> tokenKeys = stringRedisTemplate.keys(TOKEN_PREFIX + "*");
                if (tokenKeys != null) {
                    for (String k : tokenKeys) {
                        String val = stringRedisTemplate.opsForValue().get(k);
                        if (uId.equals(val)) {
                            stringRedisTemplate.delete(k);
                        }
                    }
                }

                // 3. 向 Redis im:routing 信道广播强踢命令 0x98
                try {
                    Map<String, Object> kickRoute = new HashMap<>();
                    kickRoute.put("targetUserId", uId);
                    kickRoute.put("magicNumber", 0xCAFEBABE);
                    kickRoute.put("version", 1);
                    kickRoute.put("command", 0x98); // 0x98 代表强制下线指令包
                    kickRoute.put("reason", cleanReason);
                    kickRoute.put("payload", ("【系统强踢通知】已被强制下线，原因：" + cleanReason).getBytes(StandardCharsets.UTF_8));

                    String jsonMsg = MAPPER.writeValueAsString(kickRoute);
                    stringRedisTemplate.convertAndSend("im:routing", jsonMsg);
                    log.info("已向 Redis im:routing 信道广播用户 [{}] 的强制踢下线信令 (原因: {})", uId, cleanReason);
                } catch (Exception ex) {
                    log.warn("广播强踢信令失败: {}", ex.getMessage());
                }
            }

            // 4. 发起 HTTP 关断网关节点本地 Socket 信道
            try {
                java.net.http.HttpClient client = java.net.http.HttpClient.newHttpClient();
                String targetUrl = gatewayKickUrl + (gatewayKickUrl.contains("?") ? "&" : "?") + "userId=" + java.net.URLEncoder.encode(uId, StandardCharsets.UTF_8)
                        + "&reason=" + java.net.URLEncoder.encode(cleanReason, StandardCharsets.UTF_8);
                java.net.http.HttpRequest req = java.net.http.HttpRequest.newBuilder().uri(java.net.URI.create(targetUrl)).POST(java.net.http.HttpRequest.BodyPublishers.noBody()).build();
                client.sendAsync(req, java.net.http.HttpResponse.BodyHandlers.ofString());
            } catch (Exception ex) {
                log.warn("HTTP 网关直接关断请求发起失败: {}", ex.getMessage());
            }

            log.info("管理员强制将 IM 用户 [{}] 踢下线并完全清除 Redis 会话与 TCP Socket (原因: {})", uId, cleanReason);

            response.put("success", true);
            response.put("message", "已成功将用户 [" + uId + "] 强制踢下线，关停其 Socket 信道！原因: " + cleanReason);
            return response;

        } catch (Exception e) {
            log.error("踢下线用户异常: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "踢下线失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 3. 新建 IM 登录用户 (100% 纯 JPA)
     */
    @PostMapping("/create")
    public Map<String, Object> createImUser(
            @RequestParam("userId") String userId,
            @RequestParam("password") String password,
            @RequestParam(value = "nickname", required = false) String nickname,
            @RequestParam(value = "avatar", required = false) String avatar) {

        Map<String, Object> response = new HashMap<>();
        try {
            String uId = userId.trim();
            if (uId.isEmpty() || password == null || password.trim().isEmpty()) {
                response.put("success", false);
                response.put("message", "User ID 与登录密码不能为空");
                return response;
            }

            if (userRepository.existsByUserId(uId)) {
                response.put("success", false);
                response.put("message", "该 User ID 已存在，请换一个账号");
                return response;
            }

            String finalNickname = (nickname != null && !nickname.trim().isEmpty()) ? nickname.trim() : "用户_" + uId;
            String finalAvatar = (avatar != null && !avatar.trim().isEmpty()) ? avatar.trim() : "https://api.dicebear.com/7.x/identicon/svg?seed=" + uId;

            String salt = PasswordUtils.generateSalt();
            String encryptedPassword = PasswordUtils.hashPassword(password.trim(), salt);

            UserEntity user = UserEntity.builder()
                    .userId(uId)
                    .password(encryptedPassword)
                    .salt(salt)
                    .nickname(finalNickname)
                    .avatar(finalAvatar)
                    .status(1)
                    .createTime(java.time.LocalDateTime.now())
                    .updateTime(java.time.LocalDateTime.now())
                    .build();

            userRepository.save(user);

            log.info("管理员在后台新建 IM 登录用户: [{}]", uId);

            response.put("success", true);
            response.put("message", "IM 用户创建成功！可在移动端使用该账号登录。");
            return response;

        } catch (Exception e) {
            log.error("新建 IM 用户异常: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "新建失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 4. 修改 IM 用户基础信息 (昵称, 头像, 密码) (100% 纯 JPA)
     */
    @PostMapping("/update-info")
    public Map<String, Object> updateImUserInfo(
            @RequestParam("userId") String userId,
            @RequestParam(value = "nickname", required = false) String nickname,
            @RequestParam(value = "avatar", required = false) String avatar,
            @RequestParam(value = "password", required = false) String password) {

        Map<String, Object> response = new HashMap<>();
        try {
            Optional<UserEntity> uOpt = userRepository.findByUserId(userId.trim());
            if (uOpt.isEmpty()) {
                response.put("success", false);
                response.put("message", "目标用户不存在");
                return response;
            }

            UserEntity user = uOpt.get();
            if (nickname != null && !nickname.trim().isEmpty()) {
                user.setNickname(nickname.trim());
            }
            if (avatar != null && !avatar.trim().isEmpty()) {
                user.setAvatar(avatar.trim());
            }
            if (password != null && !password.trim().isEmpty()) {
                String salt = PasswordUtils.generateSalt();
                String encryptedPassword = PasswordUtils.hashPassword(password.trim(), salt);
                user.setSalt(salt);
                user.setPassword(encryptedPassword);
            }

            userRepository.save(user);

            log.info("管理员修改了 IM 用户 [{}] 的基础信息", userId);

            response.put("success", true);
            response.put("message", "用户基础信息修改成功！");
            return response;

        } catch (Exception e) {
            log.error("修改用户基础信息异常: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "修改失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 5. 获取单个 IM 用户详情 (100% 纯 JPA)
     */
    @GetMapping("/detail")
    public Map<String, Object> getImUserDetail(@RequestParam("userId") String userId) {
        Map<String, Object> response = new HashMap<>();
        try {
            Optional<UserEntity> uOpt = userRepository.findByUserId(userId.trim());
            if (uOpt.isEmpty()) {
                response.put("success", false);
                response.put("message", "用户不存在");
                return response;
            }

            UserEntity user = uOpt.get();
            boolean isOnline = checkUserOnline(userId.trim());

            List<FriendEntity> friendEntities = friendRepository.findByUserId(userId.trim());
            List<Map<String, Object>> friends = new ArrayList<>();
            for (FriendEntity f : friendEntities) {
                Map<String, Object> fMap = new HashMap<>();
                fMap.put("userId", f.getFriendId());
                fMap.put("remark", f.getRemark());
                Optional<UserEntity> friendUserOpt = userRepository.findByUserId(f.getFriendId());
                fMap.put("nickname", friendUserOpt.map(u -> u.getNickname() != null ? u.getNickname() : f.getFriendId()).orElse(f.getFriendId()));
                fMap.put("avatar", friendUserOpt.map(UserEntity::getAvatar).orElse(""));
                fMap.put("online", checkUserOnline(f.getFriendId()));
                friends.add(fMap);
            }

            List<GroupMemberEntity> memberEntities = groupMemberRepository.findByUserId(userId.trim());
            List<Map<String, Object>> groups = new ArrayList<>();
            for (GroupMemberEntity gm : memberEntities) {
                Map<String, Object> gMap = new HashMap<>();
                gMap.put("groupId", gm.getGroupId());
                gMap.put("role", gm.getRole());
                Optional<GroupEntity> gOpt = groupRepository.findByGroupId(gm.getGroupId());
                gMap.put("groupName", gOpt.map(GroupEntity::getGroupName).orElse(gm.getGroupId()));
                gMap.put("ownerId", gOpt.map(GroupEntity::getOwnerId).orElse(""));
                gMap.put("avatar", gOpt.map(GroupEntity::getAvatar).orElse(""));
                groups.add(gMap);
            }

            Map<String, Object> userMap = new HashMap<>();
            userMap.put("userId", user.getUserId());
            userMap.put("nickname", user.getNickname());
            userMap.put("avatar", user.getAvatar());
            userMap.put("status", user.getStatus());
            userMap.put("online", isOnline);

            response.put("success", true);
            response.put("user", userMap);
            response.put("friends", friends);
            response.put("groups", groups);
            return response;

        } catch (Exception e) {
            log.error("获取用户详情异常: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "获取详情失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 6. 冻结 / 解冻 IM 账号 (若冻结则顺带打断在线会话与物理 Socket, 100% 纯 JPA)
     */
    @PostMapping("/status")
    public Map<String, Object> updateUserStatus(
            @RequestParam("userId") String userId,
            @RequestParam("status") Integer status) {

        Map<String, Object> response = new HashMap<>();
        try {
            Optional<UserEntity> uOpt = userRepository.findByUserId(userId.trim());
            if (uOpt.isEmpty()) {
                response.put("success", false);
                response.put("message", "用户不存在");
                return response;
            }

            UserEntity user = uOpt.get();
            user.setStatus(status);
            userRepository.save(user);

            // 若是冻结操作，顺带将其物理踢下线
            if (status == 0) {
                kickUserOffline(userId.trim(), "账号已被管理员冻结封禁");
            }

            log.info("管理员更新 IM 用户 [{}] 状态为: {}", userId, status);

            response.put("success", true);
            response.put("message", status == 1 ? "用户账号已恢复正常" : "用户账号已被冻结封禁，并强行踢下线！");
            return response;

        } catch (Exception e) {
            log.error("更新用户状态异常: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "状态更新失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 7. 重置 / 修改 IM 用户登录密码 (100% 纯 JPA)
     */
    @PostMapping("/reset-password")
    public Map<String, Object> resetPassword(
            @RequestParam("userId") String userId,
            @RequestParam("newPassword") String newPassword) {

        Map<String, Object> response = new HashMap<>();
        try {
            Optional<UserEntity> uOpt = userRepository.findByUserId(userId.trim());
            if (uOpt.isEmpty()) {
                response.put("success", false);
                response.put("message", "用户不存在");
                return response;
            }

            UserEntity user = uOpt.get();
            String salt = PasswordUtils.generateSalt();
            String encryptedPassword = PasswordUtils.hashPassword(newPassword.trim(), salt);

            user.setSalt(salt);
            user.setPassword(encryptedPassword);
            userRepository.save(user);

            log.info("管理员重置了 IM 用户 [{}] 的登录密码", userId);

            response.put("success", true);
            response.put("message", "用户密码已修改成功！");
            return response;

        } catch (Exception e) {
            log.error("修改密码异常: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "密码修改失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 8. 管理员强制解除双向好友关系 (100% 纯 JPA)
     */
    @PostMapping("/remove-friend")
    public Map<String, Object> removeFriend(
            @RequestParam("userId") String userId,
            @RequestParam("friendId") String friendId) {

        Map<String, Object> response = new HashMap<>();
        try {
            friendRepository.deleteByUserIdAndFriendId(userId.trim(), friendId.trim());
            friendRepository.deleteByUserIdAndFriendId(friendId.trim(), userId.trim());

            log.info("管理员强制解除了用户 [{}] 与 [{}] 的双向好友关系", userId, friendId);

            response.put("success", true);
            response.put("message", "已强制解除双向好友关系");
            return response;

        } catch (Exception e) {
            log.error("解除好友关系异常: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "解除好友失败: " + e.getMessage());
            return response;
        }
    }
}
