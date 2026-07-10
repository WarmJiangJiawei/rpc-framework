package org.ginger.im.client.sdk.listener;

import org.ginger.im.common.model.*;

/**
 * IM 消息与事件监听器回调接口
 *
 * @author ginger
 */
public interface IMMessageListener {

    /**
     * 当收到登录响应时回调
     */
    void onLoginResponse(LoginResponse response);

    /**
     * 当收到单聊消息时回调
     */
    void onChatMessage(ChatMessage message);

    /**
     * 当收到好友添加响应时回调
     */
    void onAddFriendResponse(AddFriendResponse response);

    /**
     * 当收到群聊创建响应时回调
     */
    void onCreateGroupResponse(CreateGroupResponse response);

    /**
     * 当收到群聊消息时回调
     */
    void onGroupChatMessage(GroupChatMessage message);
}
