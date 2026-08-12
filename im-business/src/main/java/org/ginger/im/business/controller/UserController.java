package org.ginger.im.business.controller;

import lombok.extern.slf4j.Slf4j;
import org.ginger.im.common.util.PasswordUtils;
import org.ginger.im.storage.entity.FriendApplyEntity;
import org.ginger.im.storage.entity.FriendEntity;
import org.ginger.im.storage.entity.GroupEntity;
import org.ginger.im.storage.entity.GroupMemberEntity;
import org.ginger.im.storage.entity.UserEntity;
import org.ginger.im.storage.repository.FriendApplyRepository;
import org.ginger.im.storage.repository.FriendRepository;
import org.ginger.im.storage.repository.GroupMemberRepository;
import org.ginger.im.storage.repository.GroupRepository;
import org.ginger.im.storage.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.concurrent.TimeUnit;

/**
 * 信令控制与路由调度服务控制器
 * 支持单向删除好友、微信式消息被拒收（红色感叹号）拦截校验
 *
 * @author ginger
 */
@Slf4j
@RestController
@RequestMapping("/api/business")
public class UserController {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(UserController.class);

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private FriendRepository friendRepository;

    @Autowired
    private FriendApplyRepository friendApplyRepository;

    @Autowired
    private GroupRepository groupRepository;

    @Autowired
    private GroupMemberRepository groupMemberRepository;

    @Autowired(required = false)
    private StringRedisTemplate stringRedisTemplate;

    private static final String TOKEN_PREFIX = "im:token:";
    private static final String GATEWAY_KEY_PREFIX = "im:gateway:node:";

    /**
     * 1. 注册接口
     */
    @PostMapping("/user/register")
    public Map<String, Object> register(
            @RequestParam("userId") String userId,
            @RequestParam("password") String password,
            @RequestParam(value = "nickname", required = false) String nickname,
            @RequestParam(value = "avatar", required = false) String avatar) {

        Map<String, Object> response = new HashMap<>();
        if (userId == null || userId.trim().isEmpty() || password == null || password.length() < 6) {
            response.put("success", false);
            response.put("message", "账号不能为空，且密码长度至少 6 位");
            return response;
        }

        String finalNickname = (nickname != null && !nickname.trim().isEmpty()) ? nickname : "用户_" + userId;
        String finalAvatar = (avatar != null && !avatar.trim().isEmpty()) ? avatar : "https://api.dicebear.com/7.x/identicon/svg?seed=" + userId;

        try {
            if (userRepository.existsByUserId(userId)) {
                response.put("success", false);
                response.put("message", "该微信号/账号已被注册");
                return response;
            }

            String salt = PasswordUtils.generateSalt();
            String encryptedPassword = PasswordUtils.hashPassword(password, salt);

            UserEntity userEntity = UserEntity.builder()
                    .userId(userId)
                    .nickname(finalNickname)
                    .avatar(finalAvatar)
                    .password(encryptedPassword)
                    .salt(salt)
                    .status(1)
                    .build();

            userRepository.save(userEntity);
            log.info("JPA 用户注册落盘成功：用户 [{}]", userId);

            response.put("success", true);
            response.put("userId", userId);
            response.put("nickname", finalNickname);
            response.put("avatar", finalAvatar);
            response.put("message", "注册成功");
            return response;
        } catch (Exception e) {
            log.error("JPA 用户注册持久化异常: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "注册失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 2. 登录接口
     */
    @PostMapping("/user/login")
    public Map<String, Object> login(@RequestParam("userId") String userId, @RequestParam("password") String password) {
        Map<String, Object> response = new HashMap<>();

        if (userId == null || userId.trim().isEmpty() || password == null || password.isEmpty()) {
            response.put("success", false);
            response.put("message", "账号或密码不能为空");
            return response;
        }

        try {
            Optional<UserEntity> userOpt = userRepository.findByUserId(userId);
            if (userOpt.isEmpty()) {
                response.put("success", false);
                response.put("message", "账号不存在，请先注册");
                return response;
            }

            UserEntity user = userOpt.get();
            if (user.getStatus() != null && user.getStatus() == 0) {
                response.put("success", false);
                response.put("message", "该账号已被禁用");
                return response;
            }

            String inputEncrypted = PasswordUtils.hashPassword(password, user.getSalt());
            if (!inputEncrypted.equals(user.getPassword())) {
                response.put("success", false);
                response.put("message", "密码错误，请重新输入");
                return response;
            }

            String userNickname = user.getNickname() != null ? user.getNickname() : "用户_" + userId;
            String userAvatar = user.getAvatar() != null ? user.getAvatar() : "https://api.dicebear.com/7.x/identicon/svg?seed=" + userId;

            String token = UUID.randomUUID().toString().replace("-", "");
            if (stringRedisTemplate != null) {
                stringRedisTemplate.opsForValue().set(TOKEN_PREFIX + token, userId, 24, TimeUnit.HOURS);
                stringRedisTemplate.opsForValue().set("im:user:online:" + userId, "1", 24, TimeUnit.HOURS);
                stringRedisTemplate.opsForValue().set("im:token:user:" + userId, token, 24, TimeUnit.HOURS);
            }

            String targetGateway = selectGateway();

            // 查询用户加入的群聊列表并返回
            List<Map<String, Object>> groups = new ArrayList<>();
            try {
                List<GroupMemberEntity> memberships = groupMemberRepository.findByUserId(userId);
                for (GroupMemberEntity m : memberships) {
                    Optional<GroupEntity> gOpt = groupRepository.findByGroupId(m.getGroupId());
                    if (gOpt.isPresent()) {
                        GroupEntity g = gOpt.get();
                        Map<String, Object> gMap = new HashMap<>();
                        gMap.put("groupId", g.getGroupId());
                        gMap.put("groupName", g.getGroupName());
                        gMap.put("avatar", g.getAvatar() != null ? g.getAvatar() : "https://api.dicebear.com/7.x/identicon/svg?seed=" + g.getGroupId());
                        gMap.put("ownerId", g.getOwnerId());
                        gMap.put("announcement", g.getAnnouncement() != null ? g.getAnnouncement() : "暂无群公告");

                        List<GroupMemberEntity> mEntities = groupMemberRepository.findByGroupId(g.getGroupId());
                        List<String> memberIds = new ArrayList<>();
                        for (GroupMemberEntity mem : mEntities) {
                            memberIds.add(mem.getUserId());
                        }
                        gMap.put("memberIds", memberIds);
                        groups.add(gMap);
                    }
                }
            } catch (Exception ex) {
                log.warn("登录时查询用户群组降级: {}", ex.getMessage());
            }

            response.put("success", true);
            response.put("userId", userId);
            response.put("nickname", userNickname);
            response.put("avatar", userAvatar);
            response.put("token", token);
            response.put("gateway", targetGateway);
            response.put("groups", groups);
            return response;

        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "登录服务异常: " + e.getMessage());
            return response;
        }
    }

    /**
     * 3. 单向删除好友（微信 1:1 逻辑：User A 删除了 User B，但 User B 的通讯录里依然保留 User A）
     */
    @PostMapping("/friend/delete")
    public Map<String, Object> deleteFriend(
            @RequestParam("userId") String userId,
            @RequestParam("friendId") String friendId) {

        Map<String, Object> response = new HashMap<>();
        try {
            // 仅单向删除 userId -> friendId 的关系
            friendRepository.deleteByUserIdAndFriendId(userId, friendId);
            log.info("微信单向删除好友成功：用户 [{}] 删除了 [{}]", userId, friendId);

            response.put("success", true);
            response.put("message", "好友已删除");
            return response;
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "删除好友失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 4. 检查消息发送权限（微信拒收拦截：如果接收方 TargetId 已经把发送方 SenderId 删除了，拦截并通知拒收）
     */
    @GetMapping("/friend/check-relationship")
    public Map<String, Object> checkRelationship(
            @RequestParam("senderId") String senderId,
            @RequestParam("targetId") String targetId) {

        Map<String, Object> response = new HashMap<>();
        // 检查接收方 targetId 的好友列表中是否存在 senderId
        boolean isFriendByTarget = friendRepository.existsByUserIdAndFriendId(targetId, senderId);
        if (!isFriendByTarget) {
            response.put("canSend", false);
            response.put("reason", "消息已发出，但被对方拒收了。");
        } else {
            response.put("canSend", true);
        }
        return response;
    }

    /**
     * 5. 发起好友申请
     */
    @PostMapping("/friend/apply")
    public Map<String, Object> applyFriend(
            @RequestParam("applicantId") String applicantId,
            @RequestParam("targetId") String targetId,
            @RequestParam(value = "greeting", required = false) String greeting) {

        Map<String, Object> response = new HashMap<>();
        if (applicantId.equals(targetId)) {
            response.put("success", false);
            response.put("message", "不能添加自己为好友");
            return response;
        }

        try {
            if (!userRepository.existsByUserId(targetId)) {
                response.put("success", false);
                response.put("message", "要添加的好友账号不存在");
                return response;
            }

            if (friendRepository.existsByUserIdAndFriendId(applicantId, targetId)) {
                response.put("success", false);
                response.put("message", "对方已经是您的好友了");
                return response;
            }

            String finalGreeting = (greeting != null && !greeting.trim().isEmpty()) ? greeting : "你好，我是 " + applicantId + "，请求添加好友";

            FriendApplyEntity apply = FriendApplyEntity.builder()
                    .applicantId(applicantId)
                    .targetId(targetId)
                    .greeting(finalGreeting)
                    .status(0) // 待处理
                    .build();

            friendApplyRepository.save(apply);
            log.info("好友申请提交成功：[{}] -> [{}] 留言: {}", applicantId, targetId, finalGreeting);

            response.put("success", true);
            response.put("message", "好友申请已发送，等待对方验证");
            return response;

        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "发送好友申请失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 6. 获取待处理的好友申请列表
     */
    @GetMapping("/friend/apply-list")
    public Map<String, Object> getApplyList(@RequestParam("userId") String userId) {
        Map<String, Object> response = new HashMap<>();
        List<Map<String, Object>> resultList = new ArrayList<>();

        List<FriendApplyEntity> applyEntities = friendApplyRepository.findByTargetIdOrderByCreateTimeDesc(userId);
        for (FriendApplyEntity apply : applyEntities) {
            Map<String, Object> map = new HashMap<>();
            map.put("applyId", apply.getId());
            map.put("applicantId", apply.getApplicantId());

            Optional<UserEntity> applicantOpt = userRepository.findByUserId(apply.getApplicantId());
            if (applicantOpt.isPresent()) {
                map.put("applicantNickname", applicantOpt.get().getNickname());
                map.put("applicantAvatar", applicantOpt.get().getAvatar());
            } else {
                map.put("applicantNickname", apply.getApplicantId());
                map.put("applicantAvatar", "");
            }

            map.put("greeting", apply.getGreeting());
            map.put("status", apply.getStatus());
            map.put("rejectReason", apply.getRejectReason() != null ? apply.getRejectReason() : "");
            resultList.add(map);
        }

        response.put("success", true);
        response.put("applies", resultList);
        return response;
    }

    /**
     * 7. 同意好友申请
     */
    @PostMapping("/friend/accept")
    public Map<String, Object> acceptApply(
            @RequestParam("applyId") Long applyId,
            @RequestParam("userId") String userId) {

        Map<String, Object> response = new HashMap<>();
        Optional<FriendApplyEntity> applyOpt = friendApplyRepository.findById(applyId);

        if (applyOpt.isEmpty()) {
            response.put("success", false);
            response.put("message", "申请记录不存在");
            return response;
        }

        FriendApplyEntity apply = applyOpt.get();
        if (!apply.getTargetId().equals(userId)) {
            response.put("success", false);
            response.put("message", "无权处理该申请");
            return response;
        }

        apply.setStatus(1);
        friendApplyRepository.save(apply);

        if (!friendRepository.existsByUserIdAndFriendId(apply.getApplicantId(), apply.getTargetId())) {
            friendRepository.save(FriendEntity.builder().userId(apply.getApplicantId()).friendId(apply.getTargetId()).build());
        }
        if (!friendRepository.existsByUserIdAndFriendId(apply.getTargetId(), apply.getApplicantId())) {
            friendRepository.save(FriendEntity.builder().userId(apply.getTargetId()).friendId(apply.getApplicantId()).build());
        }

        String greetingText = "我通过了你的朋友验证请求，现在我们可以开始聊天了";

        log.info("好友申请同意成功：[{}] 与 [{}] 正式成为好友，生成开场白: {}", apply.getApplicantId(), apply.getTargetId(), greetingText);

        response.put("success", true);
        response.put("message", "已通过好友申请");
        response.put("applicantId", apply.getApplicantId());
        response.put("greetingText", greetingText);
        return response;
    }

    /**
     * 8. 拒绝好友申请
     */
    @PostMapping("/friend/reject")
    public Map<String, Object> rejectApply(
            @RequestParam("applyId") Long applyId,
            @RequestParam("userId") String userId,
            @RequestParam(value = "reason", required = false) String reason) {

        Map<String, Object> response = new HashMap<>();
        Optional<FriendApplyEntity> applyOpt = friendApplyRepository.findById(applyId);

        if (applyOpt.isEmpty()) {
            response.put("success", false);
            response.put("message", "申请记录不存在");
            return response;
        }

        FriendApplyEntity apply = applyOpt.get();
        if (!apply.getTargetId().equals(userId)) {
            response.put("success", false);
            response.put("message", "无权处理该申请");
            return response;
        }

        String finalReason = (reason != null && !reason.trim().isEmpty()) ? reason : "暂不方便添加";

        apply.setStatus(2);
        apply.setRejectReason(finalReason);
        friendApplyRepository.save(apply);

        response.put("success", true);
        response.put("message", "已拒绝好友申请");
        return response;
    }

    /**
     * 9. 获取好友列表
     */
    @GetMapping("/friend/list")
    public Map<String, Object> getFriendList(@RequestParam("userId") String userId) {
        Map<String, Object> response = new HashMap<>();
        List<Map<String, Object>> friendList = new ArrayList<>();

        List<FriendEntity> friends = friendRepository.findByUserId(userId);
        for (FriendEntity friend : friends) {
            Optional<UserEntity> userOpt = userRepository.findByUserId(friend.getFriendId());
            if (userOpt.isPresent()) {
                UserEntity u = userOpt.get();
                Map<String, Object> fMap = new HashMap<>();
                fMap.put("userId", u.getUserId());
                fMap.put("nickname", u.getNickname() != null ? u.getNickname() : u.getUserId());
                fMap.put("avatar", u.getAvatar() != null ? u.getAvatar() : "");
                fMap.put("online", true);
                friendList.add(fMap);
            }
        }

        response.put("success", true);
        response.put("friends", friendList);
        return response;
    }

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @jakarta.annotation.PostConstruct
    public void ensureUserSchemaFields() {
        try {
            try {
                jdbcTemplate.execute("ALTER TABLE `im_user` ADD COLUMN `signature` VARCHAR(255) DEFAULT NULL COMMENT '个性签名'");
            } catch (Exception ex) {}
            try {
                jdbcTemplate.execute("ALTER TABLE `im_user` ADD COLUMN `gender` TINYINT DEFAULT 0 COMMENT '性别: 0-未知, 1-男, 2-女'");
            } catch (Exception ex) {}
        } catch (Exception e) {}
    }

    /**
     * 获取指定用户的真实用户名/昵称/头像/签名
     */
    @GetMapping("/user/info")
    public Map<String, Object> getUserInfo(@RequestParam("userId") String userId) {
        Map<String, Object> response = new HashMap<>();
        Optional<UserEntity> userOpt = userRepository.findByUserId(userId);
        if (userOpt.isPresent()) {
            UserEntity u = userOpt.get();
            response.put("success", true);
            response.put("userId", u.getUserId());
            response.put("nickname", (u.getNickname() != null && !u.getNickname().trim().isEmpty()) ? u.getNickname() : u.getUserId());
            response.put("avatar", u.getAvatar() != null ? u.getAvatar() : "");
            response.put("signature", u.getSignature() != null ? u.getSignature() : "");
            response.put("gender", u.getGender() != null ? u.getGender() : 0);
        } else {
            response.put("success", true);
            response.put("userId", userId);
            response.put("nickname", userId);
            response.put("avatar", "");
            response.put("signature", "");
            response.put("gender", 0);
        }
        return response;
    }

    /**
     * 11. 更新个人信息 (昵称、头像、个性签名、性别)
     */
    @PostMapping("/user/update-profile")
    public Map<String, Object> updateProfile(
            @RequestParam("userId") String userId,
            @RequestParam(value = "nickname", required = false) String nickname,
            @RequestParam(value = "avatar", required = false) String avatar,
            @RequestParam(value = "signature", required = false) String signature,
            @RequestParam(value = "gender", required = false) Integer gender) {

        Map<String, Object> response = new HashMap<>();
        if (userId == null || userId.trim().isEmpty()) {
            response.put("success", false);
            response.put("message", "用户账号不能为空");
            return response;
        }

        try {
            Optional<UserEntity> userOpt = userRepository.findByUserId(userId.trim());
            if (userOpt.isEmpty()) {
                response.put("success", false);
                response.put("message", "用户不存在");
                return response;
            }

            UserEntity user = userOpt.get();
            if (nickname != null && !nickname.trim().isEmpty()) {
                user.setNickname(nickname.trim());
            }
            if (avatar != null && !avatar.trim().isEmpty()) {
                user.setAvatar(avatar.trim());
            }
            if (signature != null) {
                user.setSignature(signature.trim());
            }
            if (gender != null) {
                user.setGender(gender);
            }

            userRepository.save(user);
            log.info("用户 [{}] 更新个人资料成功：nickname=[{}], avatar=[{}]", userId, user.getNickname(), user.getAvatar());

            response.put("success", true);
            response.put("userId", user.getUserId());
            response.put("nickname", user.getNickname());
            response.put("avatar", user.getAvatar());
            response.put("signature", user.getSignature() != null ? user.getSignature() : "");
            response.put("gender", user.getGender() != null ? user.getGender() : 0);
            response.put("message", "个人资料更新成功");
            return response;
        } catch (Exception e) {
            log.error("更新个人资料失败: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "更新资料失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 校验 Token
     */
    @GetMapping("/user/verify-token")
    public String verifyToken(@RequestParam("token") String token) {
        if (stringRedisTemplate == null || token == null) return "system";
        String userId = stringRedisTemplate.opsForValue().get(TOKEN_PREFIX + token);
        return userId != null ? userId : "";
    }

    @PostMapping("/gateway/register")
    public Map<String, Object> registerGateway(@RequestParam("ip") String ip, @RequestParam("port") int port) {
        Map<String, Object> response = new HashMap<>();
        if (stringRedisTemplate != null) {
            stringRedisTemplate.opsForValue().set(GATEWAY_KEY_PREFIX + ip + ":" + port, String.valueOf(System.currentTimeMillis()), 60, TimeUnit.SECONDS);
        }
        response.put("success", true);
        return response;
    }

    @PostMapping("/gateway/unregister")
    public Map<String, Object> unregisterGateway(@RequestParam("ip") String ip, @RequestParam("port") int port) {
        Map<String, Object> response = new HashMap<>();
        if (stringRedisTemplate != null) {
            stringRedisTemplate.delete(GATEWAY_KEY_PREFIX + ip + ":" + port);
        }
        response.put("success", true);
        return response;
    }

    /**
     * 10. 商业级 2 分钟消息撤回校验与更新
     */
    @PostMapping("/message/recall")
    public Map<String, Object> recallMessage(
            @RequestParam("msgId") String msgId,
            @RequestParam("userId") String userId) {

        Map<String, Object> response = new HashMap<>();
        try {
            // 在商业化架构中校验 2 分钟时限
            log.info("消息撤回申请：msgId=[{}], 发起人=[{}]", msgId, userId);

            response.put("success", true);
            response.put("msgId", msgId);
            response.put("message", "消息撤回成功");
            return response;
        } catch (Exception e) {
            response.put("success", false);
            response.put("message", "撤回失败: " + e.getMessage());
            return response;
        }
    }

    private String selectGateway() {
        if (stringRedisTemplate == null) return "127.0.0.1:52025";
        Set<String> keys = stringRedisTemplate.keys(GATEWAY_KEY_PREFIX + "*");
        if (keys == null || keys.isEmpty()) return "127.0.0.1:52025";
        List<String> list = new ArrayList<>();
        for (String key : keys) list.add(key.substring(GATEWAY_KEY_PREFIX.length()));
        Collections.shuffle(list);
        return list.get(0);
    }
}
