package org.ginger.im.gateway.disruptor;

import com.lmax.disruptor.EventHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import lombok.extern.slf4j.Slf4j;

/**
 * Disruptor 消费者处理器
 * 异步处理从队列中消费出来的消息事件，彻底解耦 Netty I/O 线程
 *
 * @author ginger
 */
@Slf4j
public class MessageEventHandler implements EventHandler<MessageEvent> {

    private static final com.fasterxml.jackson.databind.ObjectMapper MAPPER = 
            new com.fasterxml.jackson.databind.ObjectMapper();

    @Override
    public void onEvent(MessageEvent event, long sequence, boolean endOfBatch) throws Exception {
        ChannelHandlerContext ctx = event.getCtx();
        String payload = event.getPayload();
        String channelId = ctx.channel().id().asShortText();

        log.info("[Disruptor-Consumer] Consumed Message: seq={}, channelId={}, payload={}", 
                sequence, channelId, payload);

        try {
            // 1. 解析负载，转换为 ChatMessageDTO 实体，支持 JSON 解析 fallback
            org.ginger.im.gateway.dto.ChatMessageDTO dto;
            try {
                dto = MAPPER.readValue(payload, org.ginger.im.gateway.dto.ChatMessageDTO.class);
            } catch (Exception e) {
                // 若非标准 JSON 格式，则直接构造纯文本 DTO 包装进行校验
                dto = org.ginger.im.gateway.dto.ChatMessageDTO.builder()
                        .senderId("system")
                        .receiverId("system")
                        .content(payload)
                        .build();
            }

            // 1.1 保证 msgId 与单调递增 seqId
            if (dto.getMsgId() == null || dto.getMsgId().isEmpty()) {
                dto.setMsgId(java.util.UUID.randomUUID().toString().replace("-", ""));
            }
            if (dto.getSeqId() <= 0) {
                dto.setSeqId(generateNextSeqId());
            }

            // 2. 调用企业级动态风控沙箱引擎评估策略管线 (含 50ms 熔断保护与合规处置动作)
            org.ginger.im.risk.dto.RuleEvalResult evalResult = org.ginger.im.risk.engine.GroovyEngineManager.getInstance()
                    .evaluatePipeline(dto);

            // 3. 根据企业风控处置动作 (Action Mode) 实施关断拦截或分流
            org.ginger.im.gateway.codec.ImProtocolMessage replyMsg;
            if (!evalResult.isPassed()) {
                String action = evalResult.getActionType();
                log.warn("[Disruptor-Consumer] Message from [{}] triggered risk rule [{}] (Action={}): {}", 
                        channelId, evalResult.getMatchedRuleKey(), action, dto.getContent());

                if ("SILENT_DROP".equalsIgnoreCase(action)) {
                    // 静默丢弃模式：回写成功 ACK 骗过发信方，但既不存库也不路由推送
                    byte[] replyBytes = ("【TCP回执】消息已接收: " + dto.getContent()).getBytes(java.nio.charset.StandardCharsets.UTF_8);
                    replyMsg = org.ginger.im.gateway.codec.ImProtocolMessage.builder()
                            .magicNumber(0xCAFEBABE)
                            .version((byte) 1)
                            .command((byte) 0x99)
                            .length(replyBytes.length)
                            .payload(replyBytes)
                            .build();
                } else if ("WARN".equalsIgnoreCase(action)) {
                    // 告警模式：标记违规日志后放行存库与推送
                    dispatchToStorage(dto);
                    routeMessageToReceiver(dto);
                    byte[] replyBytes = ("【风控合规告警放行】消息已投递: " + dto.getContent()).getBytes(java.nio.charset.StandardCharsets.UTF_8);
                    replyMsg = org.ginger.im.gateway.codec.ImProtocolMessage.builder()
                            .magicNumber(0xCAFEBABE)
                            .version((byte) 1)
                            .command((byte) 0x99)
                            .length(replyBytes.length)
                            .payload(replyBytes)
                            .build();
                } else {
                    // 默认 REJECT / REVIEW 模式：物理关断阻断，回传 0x03 拦截包
                    byte[] replyBytes = ("【风控合规关断】消息包含合规敏感内容 [" + evalResult.getMatchedRuleName() + "]，发送失败。").getBytes(java.nio.charset.StandardCharsets.UTF_8);
                    replyMsg = org.ginger.im.gateway.codec.ImProtocolMessage.builder()
                            .magicNumber(0xCAFEBABE)
                            .version((byte) 1)
                            .command((byte) 0x03) // 0x03 代表被风控拦截
                            .length(replyBytes.length)
                            .payload(replyBytes)
                            .build();
                }
            } else {
                // 3.1 风控校验通过，异步分流调度至存储/业务微服务层进行 MySQL/Redis/Clickhouse 持久化
                dispatchToStorage(dto);

                // 3.2 路由分发给接收方（单聊下行）
                routeMessageToReceiver(dto);

                byte[] replyBytes = ("【风控安全审计通过】消息已投递: " + dto.getContent()).getBytes(java.nio.charset.StandardCharsets.UTF_8);
                replyMsg = org.ginger.im.gateway.codec.ImProtocolMessage.builder()
                        .magicNumber(0xCAFEBABE)
                        .version((byte) 1)
                        .command((byte) 0x04) // 0x04 代表审计通过并已分发完成
                        .length(replyBytes.length)
                        .payload(replyBytes)
                        .build();
            }
            ctx.channel().writeAndFlush(replyMsg);

        } catch (Exception e) {
            log.error("[Disruptor-Consumer] Error processing message on sequence: {}", sequence, e);
        }
    }

    private static final java.util.concurrent.atomic.AtomicLong SEQ_COUNTER = new java.util.concurrent.atomic.AtomicLong(1);

    private long generateNextSeqId() {
        return System.currentTimeMillis() * 1000 + (SEQ_COUNTER.getAndIncrement() % 1000);
    }

    private static final java.util.concurrent.ExecutorService GROUP_FANOUT_POOL = 
            java.util.concurrent.Executors.newFixedThreadPool(8, r -> {
                Thread thread = new Thread(r, "group-fanout-worker");
                thread.setDaemon(true);
                return thread;
            });

    /**
     * 路由下行分发给具体的接收方（单聊直投/集群路由 或 群聊异步写扩散广播）
     */
    private void routeMessageToReceiver(org.ginger.im.gateway.dto.ChatMessageDTO dto) {
        String receiverId = dto.getReceiverId();
        if (receiverId == null || "system".equalsIgnoreCase(receiverId)) {
            return;
        }

        // 判断是否为群聊消息 (chatType = 1 或 receiverId 以 group- 开头 或 groupId 非空)
        boolean isGroup = dto.getChatType() == 1 
                || (dto.getGroupId() != null && !dto.getGroupId().isEmpty())
                || receiverId.startsWith("group-");

        if (isGroup) {
            routeGroupChatAsync(dto);
        } else {
            routeSingleChat(dto);
        }
    }

    private void routeSingleChat(org.ginger.im.gateway.dto.ChatMessageDTO dto) {
        String receiverId = dto.getReceiverId();
        try {
            org.ginger.im.common.IMProtocol protocol = org.ginger.im.common.IMProtocol.builder()
                    .command((byte) 5)
                    .version("1.0")
                    .msgId(dto.getMsgId())
                    .seqId(dto.getSeqId())
                    .senderId(dto.getSenderId())
                    .receiverId(receiverId)
                    .chatType(0)
                    .msgType(0)
                    .content(dto.getContent())
                    .timestamp(System.currentTimeMillis())
                    .build();

            // 注册到 UnackedMessageManager 进行 ACK 跟踪，超时自动转落离线表
            org.ginger.im.gateway.session.UnackedMessageManager.getInstance().addPendingMessage(protocol);

            // 组装聊天消息 TCP 数据包 (CMD = 0x05)
            byte[] payloadBytes = MAPPER.writeValueAsBytes(dto);
            org.ginger.im.gateway.codec.ImProtocolMessage routeMsg = org.ginger.im.gateway.codec.ImProtocolMessage.builder()
                    .magicNumber(0xCAFEBABE)
                    .version((byte) 1)
                    .command((byte) 0x05) // 0x05 代表聊天消息下发
                    .length(payloadBytes.length)
                    .payload(payloadBytes)
                    .build();

            org.ginger.im.gateway.session.LocalSessionManager sessionManager = 
                    org.ginger.im.gateway.session.LocalSessionManager.getInstance();

            if (sessionManager.isOnlineLocally(receiverId)) {
                // 1. 本地信道直接投递
                io.netty.channel.Channel targetChannel = sessionManager.getChannel(receiverId);
                if (targetChannel != null && targetChannel.isActive()) {
                    targetChannel.writeAndFlush(routeMsg);
                    log.info("[Route-Single] Message direct routed locally to user: {} (msgId={}, seqId={})", 
                            receiverId, dto.getMsgId(), dto.getSeqId());
                }
            } else {
                // 2. 跨节点 Redis Pub/Sub 广播
                org.ginger.im.gateway.route.RedisRouteManager.getInstance().publishRoute(receiverId, routeMsg);
                log.info("[Route-Single] User [{}] not online locally, broadcasted cluster route.", receiverId);
            }
        } catch (Exception e) {
            log.error("Failed to route single message to receiver: {}", receiverId, e);
        }
    }

    /**
     * 高性能异步群聊写扩散 (Write Fanout) 广播派发
     */
    private void routeGroupChatAsync(org.ginger.im.gateway.dto.ChatMessageDTO dto) {
        String groupId = (dto.getGroupId() != null && !dto.getGroupId().isEmpty()) ? dto.getGroupId() : dto.getReceiverId();
        dto.setChatType(1);
        dto.setGroupId(groupId);

        GROUP_FANOUT_POOL.submit(() -> {
            try {
                // 1. 异步查询群成员列表 (请求业务信令服务，或获取缓存)
                java.util.Set<String> members = fetchGroupMembers(groupId);
                log.info("[Route-Group] Fanout broadcasting message [msgId={}] for group [{}]. Total members: {}", 
                        dto.getMsgId(), groupId, members.size());

                org.ginger.im.gateway.session.LocalSessionManager sessionManager = 
                        org.ginger.im.gateway.session.LocalSessionManager.getInstance();

                for (String memberId : members) {
                    // 2. 排除发送者自己
                    if (memberId.equals(dto.getSenderId())) {
                        continue;
                    }

                    // 3. 构建成员专属下行 IMProtocol 载荷
                    org.ginger.im.common.IMProtocol memberProtocol = org.ginger.im.common.IMProtocol.builder()
                            .command((byte) 5)
                            .version("1.0")
                            .msgId(dto.getMsgId())
                            .seqId(dto.getSeqId())
                            .senderId(dto.getSenderId())
                            .receiverId(memberId)
                            .chatType(1)
                            .msgType(0)
                            .content(dto.getContent())
                            .timestamp(System.currentTimeMillis())
                            .build();

                    org.ginger.im.gateway.session.UnackedMessageManager.getInstance().addPendingMessage(memberProtocol);

                    org.ginger.im.gateway.dto.ChatMessageDTO memberDto = org.ginger.im.gateway.dto.ChatMessageDTO.builder()
                            .msgId(dto.getMsgId())
                            .seqId(dto.getSeqId())
                            .chatType(1)
                            .groupId(groupId)
                            .senderId(dto.getSenderId())
                            .receiverId(memberId)
                            .content(dto.getContent())
                            .build();

                    byte[] payloadBytes = MAPPER.writeValueAsBytes(memberDto);
                    org.ginger.im.gateway.codec.ImProtocolMessage routeMsg = org.ginger.im.gateway.codec.ImProtocolMessage.builder()
                            .magicNumber(0xCAFEBABE)
                            .version((byte) 1)
                            .command((byte) 0x05)
                            .length(payloadBytes.length)
                            .payload(payloadBytes)
                            .build();

                    // 4. 判断成员在线位置并派发
                    if (sessionManager.isOnlineLocally(memberId)) {
                        io.netty.channel.Channel targetChannel = sessionManager.getChannel(memberId);
                        if (targetChannel != null && targetChannel.isActive()) {
                            targetChannel.writeAndFlush(routeMsg);
                            log.info("[Route-Group] Fanout message delivered locally to group member: {}", memberId);
                        }
                    } else {
                        org.ginger.im.gateway.route.RedisRouteManager.getInstance().publishRoute(memberId, routeMsg);
                        log.info("[Route-Group] Fanout message broadcasted to cluster for remote member: {}", memberId);
                    }
                }
            } catch (Exception e) {
                log.error("[Route-Group] Error in group message write-fanout for group [{}]", groupId, e);
            }
        });
    }

    /**
     * 本地记录缓存结合 HTTP 远程查询群成员列表
     */
    private static final java.util.concurrent.ConcurrentHashMap<String, java.util.Set<String>> LOCAL_GROUP_MEMBERS_CACHE = 
            new java.util.concurrent.ConcurrentHashMap<>();

    public static void cacheLocalGroupMembers(String groupId, java.util.Set<String> members) {
        LOCAL_GROUP_MEMBERS_CACHE.put(groupId, members);
    }

    private java.util.Set<String> fetchGroupMembers(String groupId) {
        java.util.Set<String> cached = LOCAL_GROUP_MEMBERS_CACHE.get(groupId);
        if (cached != null && !cached.isEmpty()) {
            return cached;
        }

        try {
            String baseUrl = System.getProperty("im.business.base-url", "http://localhost:8081");
            String url = baseUrl + "/api/business/group/members?groupId=" + groupId;
            java.net.http.HttpRequest request = java.net.http.HttpRequest.newBuilder()
                    .uri(java.net.URI.create(url))
                    .GET()
                    .build();

            java.net.http.HttpResponse<String> response = CLIENT.send(request, java.net.http.HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) {
                java.util.Set<String> list = MAPPER.readValue(response.body(), new com.fasterxml.jackson.core.type.TypeReference<java.util.Set<String>>() {});
                if (list != null && !list.isEmpty()) {
                    LOCAL_GROUP_MEMBERS_CACHE.put(groupId, list);
                    return list;
                }
            }
        } catch (Exception e) {
            log.debug("[Route-Group] Business service unreachable, returning fallback group members.");
        }
        return java.util.Collections.emptySet();
    }

    private static final java.net.http.HttpClient CLIENT = java.net.http.HttpClient.newHttpClient();

    /**
     * 异步、非阻塞式地将消息投递到 im-business 持久化信令接口中
     */
    private void dispatchToStorage(org.ginger.im.gateway.dto.ChatMessageDTO dto) {
        try {
            org.ginger.im.common.IMProtocol protocol = org.ginger.im.common.IMProtocol.builder()
                    .command((byte) 5)
                    .version("1.0")
                    .msgId(dto.getMsgId())
                    .seqId(dto.getSeqId())
                    .senderId(dto.getSenderId())
                    .receiverId(dto.getReceiverId())
                    .chatType(0) // 单聊
                    .msgType(0)  // 文本
                    .content(dto.getContent())
                    .timestamp(System.currentTimeMillis())
                    .build();

            String json = MAPPER.writeValueAsString(protocol);
            String baseUrl = System.getProperty("im.business.base-url", "http://localhost:8081");
            java.net.http.HttpRequest request = java.net.http.HttpRequest.newBuilder()
                    .uri(java.net.URI.create(baseUrl + "/api/business/message/send"))
                    .header("Content-Type", "application/json")
                    .POST(java.net.http.HttpRequest.BodyPublishers.ofString(json))
                    .build();

            CLIENT.sendAsync(request, java.net.http.HttpResponse.BodyHandlers.ofString())
                    .thenAccept(response -> {
                        log.info("[Disruptor-Consumer] Dispatched message to storage: HTTP Status={}", response.statusCode());
                    })
                    .exceptionally(ex -> {
                        log.warn("[Disruptor-Consumer] Failed to dispatch message to storage layer asynchronously (server offline or port 8081 unreachable)");
                        return null;
                    });
        } catch (Exception e) {
            log.error("[Disruptor-Consumer] Failed to serialize or build dispatch request", e);
        }
    }
}
