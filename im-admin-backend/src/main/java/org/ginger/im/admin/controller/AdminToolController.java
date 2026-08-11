package org.ginger.im.admin.controller;

import lombok.extern.slf4j.Slf4j;
import org.ginger.im.storage.entity.FriendEntity;
import org.ginger.im.storage.entity.GroupEntity;
import org.ginger.im.storage.entity.GroupMemberEntity;
import org.ginger.im.storage.entity.UserEntity;
import org.ginger.im.storage.repository.FriendRepository;
import org.ginger.im.storage.repository.GroupMemberRepository;
import org.ginger.im.storage.repository.GroupRepository;
import org.ginger.im.storage.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@Slf4j
@RestController
@RequestMapping("/api/admin/im/tools")
@CrossOrigin(origins = "*")
public class AdminToolController {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private FriendRepository friendRepository;

    @Autowired
    private GroupRepository groupRepository;

    @Autowired
    private GroupMemberRepository groupMemberRepository;

    /**
     * 1. 运营留存工具：自动为指定用户强制添加好友 (100% 纯 JPA)
     */
    @PostMapping("/add-friend")
    public Map<String, Object> autoAddFriend(
            @RequestParam("userId") String userId,
            @RequestParam("friendId") String friendId,
            @RequestParam(value = "remark", required = false) String remark) {

        Map<String, Object> response = new HashMap<>();
        try {
            String uId = userId.trim();
            String fId = friendId.trim();

            if (uId.equals(fId)) {
                response.put("success", false);
                response.put("message", "不能将用户自己添加为好友");
                return response;
            }

            Optional<UserEntity> u1Opt = userRepository.findByUserId(uId);
            Optional<UserEntity> u2Opt = userRepository.findByUserId(fId);

            if (u1Opt.isEmpty() || u2Opt.isEmpty()) {
                response.put("success", false);
                response.put("message", "目标用户或好友账号不存在，请核对 User ID");
                return response;
            }

            String customRemark = (remark != null && !remark.trim().isEmpty()) ? remark.trim() : "官方服务账号";

            // 保存方向 1: uId -> fId
            if (!friendRepository.existsByUserIdAndFriendId(uId, fId)) {
                friendRepository.save(FriendEntity.builder()
                        .userId(uId)
                        .friendId(fId)
                        .remark(customRemark)
                        .build());
            }

            // 保存方向 2: fId -> uId
            if (!friendRepository.existsByUserIdAndFriendId(fId, uId)) {
                friendRepository.save(FriendEntity.builder()
                        .userId(fId)
                        .friendId(uId)
                        .remark(u1Opt.get().getNickname() != null ? u1Opt.get().getNickname() : uId)
                        .build());
            }

            log.info("[RetentionTool] 运营工具自动为用户 [{}] 添加好友 [{}] 成功", uId, fId);

            response.put("success", true);
            response.put("message", "自动添加好友成功！目标用户双向关系已建立");
            return response;

        } catch (Exception e) {
            log.error("自动加好友异常: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "自动添加好友失败: " + e.getMessage());
            return response;
        }
    }

    /**
     * 2. 运营留存工具：自动为指定用户拉入指定群组 (100% 纯 JPA)
     */
    @PostMapping("/add-group-member")
    public Map<String, Object> autoAddGroupMember(
            @RequestParam("groupId") String groupId,
            @RequestParam("userId") String userId,
            @RequestParam(value = "role", defaultValue = "0") Integer role) {

        Map<String, Object> response = new HashMap<>();
        try {
            String gId = groupId.trim();
            String uId = userId.trim();

            Optional<GroupEntity> gOpt = groupRepository.findByGroupId(gId);
            if (gOpt.isEmpty()) {
                response.put("success", false);
                response.put("message", "目标群组不存在，请检查群 ID");
                return response;
            }

            Optional<UserEntity> uOpt = userRepository.findByUserId(uId);
            if (uOpt.isEmpty()) {
                response.put("success", false);
                response.put("message", "目标用户不存在，请检查 User ID");
                return response;
            }

            if (groupMemberRepository.existsByGroupIdAndUserId(gId, uId)) {
                response.put("success", false);
                response.put("message", "该用户已经是该群组成员，无需重复添加");
                return response;
            }

            groupMemberRepository.save(GroupMemberEntity.builder()
                    .groupId(gId)
                    .userId(uId)
                    .role(role)
                    .joinTime(new Date())
                    .build());

            log.info("[RetentionTool] 运营工具自动将用户 [{}] 拉入群组 [{}] 成功", uId, gId);

            response.put("success", true);
            response.put("message", "已自动将用户拉入该群组！");
            return response;

        } catch (Exception e) {
            log.error("自动拉群异常: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "自动拉群失败: " + e.getMessage());
            return response;
        }
    }
}
