package org.ginger.im.common.protocol;

/**
 * IM 协议命令标识
 *
 * @author ginger
 */
public interface Command {
    /**
     * 登录请求
     */
    byte LOGIN_REQUEST = 1;

    /**
     * 登录响应
     */
    byte LOGIN_RESPONSE = 2;

    /**
     * 单聊聊天消息
     */
    byte CHAT_MESSAGE = 3;

    /**
     * 添加好友请求
     */
    byte ADD_FRIEND_REQUEST = 4;

    /**
     * 添加好友响应
     */
    byte ADD_FRIEND_RESPONSE = 5;

    /**
     * 创建群聊请求
     */
    byte CREATE_GROUP_REQUEST = 6;

    /**
     * 创建群聊响应
     */
    byte CREATE_GROUP_RESPONSE = 7;

    /**
     * 群聊聊天消息
     */
    byte GROUP_CHAT_MESSAGE = 8;

    /**
     * 历史消息拉取请求
     */
    byte HISTORY_REQUEST = 9;

    /**
     * 历史消息拉取响应
     */
    byte HISTORY_RESPONSE = 10;

    /**
     * 注册账号请求
     */
    byte REGISTER_REQUEST = 11;

    /**
     * 注册账号响应
     */
    byte REGISTER_RESPONSE = 12;

    /**
     * 好友在线状态变更通知
     */
    byte FRIEND_STATUS_NOTIFICATION = 13;
}
