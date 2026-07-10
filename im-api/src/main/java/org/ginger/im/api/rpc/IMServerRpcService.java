package org.ginger.im.api.rpc;

import org.ginger.im.common.model.ChatMessage;
import org.ginger.im.common.model.GroupChatMessage;

/**
 * 分布式网关节点间转发消息的 RPC 服务接口
 *
 * @author ginger
 */
public interface IMServerRpcService {
    /**
     * 将消息跨网关转发给该网关上维持长连接的目标用户
     *
     * @param toUserId 接收人用户 ID
     * @param message  转发的单聊消息包
     * @return 是否成功写入到目标用户的 Socket 缓存中
     */
    boolean forwardMessage(String toUserId, ChatMessage message);

    /**
     * 将群消息跨网关转发给该网关上维持长连接的目标用户
     *
     * @param toUserId 接收人用户 ID
     * @param message  转发的群聊消息包
     * @return 是否成功写入到目标用户的 Socket 缓存中
     */
    boolean forwardGroupMessage(String toUserId, GroupChatMessage message);
}
