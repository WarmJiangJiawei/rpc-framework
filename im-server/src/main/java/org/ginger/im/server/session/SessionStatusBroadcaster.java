package org.ginger.im.server.session;

import io.netty.channel.Channel;
import org.ginger.im.common.model.FriendStatusNotification;
import org.ginger.im.db.entity.ImFriend;
import org.ginger.im.db.mapper.ImFriendMapper;
import org.ginger.im.server.util.SpringContextHolder;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 用户在线/下线状态变更的实时广播组件
 *
 * @author ginger
 */
public class SessionStatusBroadcaster {
    private static final Logger log = LoggerFactory.getLogger(SessionStatusBroadcaster.class);

    /**
     * 将某个用户的在线状态变更广播给其所有的在线好友
     *
     * @param userId 状态变更的用户 ID
     * @param online 是否在线: true-上线, false-下线
     */
    public static void broadcast(String userId, boolean online) {
        log.info("Broadcasting online status for user [{}], status: [online={}]", userId, online);
        try {
            // 1. 获取该用户的所有双向好友
            ImFriendMapper friendMapper = SpringContextHolder.getBean(ImFriendMapper.class);
            Set<String> friendIds = new HashSet<>();
            
            List<ImFriend> list1 = friendMapper.selectList(new QueryWrapper<ImFriend>()
                    .eq("user_id", userId)
                    .eq("status", 1));
            for (ImFriend f : list1) {
                friendIds.add(f.getFriendId());
            }
            
            List<ImFriend> list2 = friendMapper.selectList(new QueryWrapper<ImFriend>()
                    .eq("friend_id", userId)
                    .eq("status", 1));
            for (ImFriend f : list2) {
                friendIds.add(f.getUserId());
            }

            if (friendIds.isEmpty()) {
                log.info("User [{}] has no friends to broadcast status to.", userId);
                return;
            }

            // 2. 创建状态通知数据包
            FriendStatusNotification notification = FriendStatusNotification.builder()
                    .userId(userId)
                    .online(online)
                    .build();

            // 3. 实时推入所有已连入当前网关节点的在线好友通道
            int pushCount = 0;
            for (String friendId : friendIds) {
                Channel channel = LocalSessionManager.getChannel(friendId);
                if (channel != null && channel.isActive()) {
                    channel.writeAndFlush(notification);
                    pushCount++;
                }
            }
            log.info("Pushed online status notification of user [{}] to [{}] local online friends.", userId, pushCount);
        } catch (Exception e) {
            log.error("Failed to broadcast session status for user: [{}]", userId, e);
        }
    }
}
