package org.ginger.im.client;

import org.ginger.im.client.sdk.GingerIMClient;
import org.ginger.im.client.sdk.listener.IMMessageListener;
import org.ginger.im.common.model.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Scanner;

/**
 * IM 聊天客户端入口启动类 (基于 SDK 重构示例)
 *
 * @author ginger
 */
public class IMClientApp implements IMMessageListener {
    private static final Logger log = LoggerFactory.getLogger(IMClientApp.class);

    private final GingerIMClient client;
    private String myUserId;

    public IMClientApp(String host, int port) {
        this.client = new GingerIMClient(host, port);
        this.client.registerListener(this);
    }

    public void start() {
        try {
            client.connect();
            // 启动独立线程引导控制台输入，不阻塞 Netty I/O 线程
            new Thread(this::startChatSession, "im-client-input-thread").start();
        } catch (Exception e) {
            log.error("Failed to start IM Client Console Demo", e);
            stop();
        }
    }

    private void startChatSession() {
        Scanner scanner = new Scanner(System.in);

        // 1. 输入自己的 UserID 进行上线注册
        System.out.print("请输入您自己的在线用户ID以登录上线 -> ");
        myUserId = scanner.nextLine().trim();
        while (myUserId.isEmpty()) {
            System.out.print("用户ID不能为空，请重新输入 -> ");
            myUserId = scanner.nextLine().trim();
        }

        // 2. 发送登录请求 (使用 SDK 接口)
        client.login(myUserId);

        // 简短等待以防控制台提示语重叠
        try {
            Thread.sleep(1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        // 3. 循环发送聊天消息的控制台指令
        System.out.println("====== [IM 命令行对话指南] ======");
        System.out.println(" 格式: [接收方用户ID]:[发送的消息文本] (例如 B:hello )");
        System.out.println(" 退出: 输入 exit");
        System.out.println("=================================");

        while (true) {
            System.out.print("请发送消息 [格式: 接收方用户ID:消息内容] -> ");
            String line = scanner.nextLine().trim();
            if ("exit".equalsIgnoreCase(line)) {
                System.out.println(">>> 正在下线退出聊天...");
                break;
            }
            if (line.isEmpty()) {
                continue;
            }

            int colonIndex = line.indexOf(":");
            if (colonIndex <= 0 || colonIndex == line.length() - 1) {
                System.out.println("❌ 指令格式错误！请严格按照 [用户ID:消息内容] 的格式输入。");
                continue;
            }

            String toUserId = line.substring(0, colonIndex).trim();
            String messageText = line.substring(colonIndex + 1).trim();

            // 发包 (使用 SDK 接口，消息类型 0: 文本)
            client.sendPrivateMessage(toUserId, messageText, 0);
        }

        stop();
    }

    public void stop() {
        client.disconnect();
        System.out.println(">>> 客户端已优雅关闭退出。");
    }

    // ==========================================
    // SDK 监听器接口实现
    // ==========================================

    @Override
    public void onLoginResponse(LoginResponse response) {
        if (response.isSuccess()) {
            System.out.println(String.format("\n🔔 [登录成功] 服务端回复: %s", response.getMessage()));
        } else {
            System.out.println(String.format("\n❌ [登录失败] 服务端回复: %s", response.getMessage()));
        }
        System.out.print("请发送消息 [格式: 接收方用户ID:消息内容] -> ");
    }

    @Override
    public void onChatMessage(ChatMessage message) {
        // 终端友好交互排版打印收到消息
        System.out.println("\n------------------------------------------------");
        System.out.println(String.format(" 📬 [收到新消息] 发送人: [%s]", message.getFromUserId()));
        System.out.println(String.format(" 💬 内容: %s", message.getMessage()));
        System.out.println("------------------------------------------------");
        System.out.print("请发送消息 [格式: 接收方用户ID:消息内容] -> ");
    }

    @Override
    public void onAddFriendResponse(AddFriendResponse response) {
        System.out.println(String.format("\n🤝 [好友添加通知] 结果: %s, 好友ID: %s, 最新列表: %s",
                response.isSuccess() ? "成功" : "失败", response.getFriendId(), response.getFriends()));
        System.out.print("请发送消息 [格式: 接收方用户ID:消息内容] -> ");
    }

    @Override
    public void onCreateGroupResponse(CreateGroupResponse response) {
        System.out.println(String.format("\n👥 [创建群组通知] 结果: %s, 群组ID: %s, 群名: %s, 成员: %s",
                response.isSuccess() ? "成功" : "失败", response.getGroupId(), response.getGroupName(), response.getMemberIds()));
        System.out.print("请发送消息 [格式: 接收方用户ID:消息内容] -> ");
    }

    @Override
    public void onGroupChatMessage(GroupChatMessage message) {
        System.out.println("\n------------------------------------------------");
        System.out.println(String.format(" 📬 [收到群聊消息] 群ID: [%s], 发送人: [%s]", message.getToGroupId(), message.getFromUserId()));
        System.out.println(String.format(" 💬 内容: %s", message.getMessage()));
        System.out.println("------------------------------------------------");
        System.out.print("请发送消息 [格式: 接收方用户ID:消息内容] -> ");
    }

    public static void main(String[] args) {
        String host = "127.0.0.1";
        int port = 9001;

        if (args.length >= 2) {
            host = args[0];
            port = Integer.parseInt(args[1]);
        }

        IMClientApp clientApp = new IMClientApp(host, port);
        clientApp.start();
    }
}
