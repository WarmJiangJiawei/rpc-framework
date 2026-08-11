package org.ginger.im.admin.controller;

import lombok.extern.slf4j.Slf4j;
import org.ginger.im.storage.repository.FriendRepository;
import org.ginger.im.storage.repository.GroupRepository;
import org.ginger.im.storage.repository.MessageRepository;
import org.ginger.im.storage.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@Slf4j
@RestController
@RequestMapping("/api/admin/dashboard")
@CrossOrigin(origins = "*")
public class AdminDashboardController {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private FriendRepository friendRepository;

    @Autowired
    private GroupRepository groupRepository;

    @Autowired
    private MessageRepository messageRepository;

    /**
     * 大盘核心指标统计数据 (100% 纯 JPA)
     */
    @GetMapping("/stats")
    public Map<String, Object> getDashboardStats() {
        Map<String, Object> response = new HashMap<>();
        try {
            // 1. IM 注册用户总数 (JPA)
            long totalUsers = userRepository.count();

            // 2. 好友对总数 (双向记录数 / 2, JPA)
            long totalFriends = friendRepository.count() / 2;

            // 3. 群聊总数 (JPA)
            long totalGroups = groupRepository.count();

            // 4. 消息日志总数 (JPA)
            long totalMessages = messageRepository.count();

            // 5. 今日新增消息数 (JPA)
            Calendar cal = Calendar.getInstance();
            cal.set(Calendar.HOUR_OF_DAY, 0);
            cal.set(Calendar.MINUTE, 0);
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);
            Date todayStart = cal.getTime();

            long todayMessages = messageRepository.countByCreatedTimeGreaterThanEqual(todayStart);

            // 6. 今日活跃用户数 (JPA)
            long todayActiveUsers = messageRepository.countDistinctSenderIdByCreatedTimeGreaterThanEqual(todayStart);

            Map<String, Object> stats = new HashMap<>();
            stats.put("totalUsers", totalUsers);
            stats.put("totalFriends", totalFriends);
            stats.put("totalGroups", totalGroups);
            stats.put("totalMessages", totalMessages);
            stats.put("todayMessages", todayMessages);
            stats.put("todayActiveUsers", todayActiveUsers);

            response.put("success", true);
            response.put("stats", stats);
            return response;

        } catch (Exception e) {
            log.error("获取控制台大盘统计异常: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("message", "获取大盘数据失败: " + e.getMessage());
            return response;
        }
    }
}
