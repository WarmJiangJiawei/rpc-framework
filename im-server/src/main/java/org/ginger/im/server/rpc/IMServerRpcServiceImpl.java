package org.ginger.im.server.rpc;

import io.netty.channel.Channel;
import org.ginger.im.common.model.*;
import org.ginger.im.api.rpc.IMServerRpcService;
import org.ginger.im.server.session.LocalSessionManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 分布式转发 RPC 服务的真实实现类
 *
 * @author ginger
 */
public class IMServerRpcServiceImpl implements IMServerRpcService {
    private static final Logger log = LoggerFactory.getLogger(IMServerRpcServiceImpl.class);

    @Override
    public boolean forwardMessage(String toUserId, ChatMessage message) {
        log.info("RPC Service: received forwarded message to target user: [{}]", toUserId);

        // 1. 从本地长连接 Session 映射表中查找用户的网关连接
        Channel targetChannel = LocalSessionManager.getChannel(toUserId);
        if (targetChannel != null && targetChannel.isActive()) {
            // 2. 写入 Netty 通道下发给客户端
            targetChannel.writeAndFlush(message);
            log.info("RPC Service: successfully pushed forwarded message to local client: [{}]", toUserId);
            return true;
        }

        log.warn("RPC Service: local connection for user [{}] not found or already offline.", toUserId);
        return false;
    }

    @Override
    public boolean forwardGroupMessage(String toUserId, GroupChatMessage message) {
        log.info("RPC Service: received forwarded group message to target user: [{}]", toUserId);
        Channel targetChannel = LocalSessionManager.getChannel(toUserId);
        if (targetChannel != null && targetChannel.isActive()) {
            targetChannel.writeAndFlush(message);
            log.info("RPC Service: successfully pushed forwarded group message to local client: [{}]", toUserId);
            return true;
        }
        log.warn("RPC Service: local connection for user [{}] not found for group message.", toUserId);
        return false;
    }
}
