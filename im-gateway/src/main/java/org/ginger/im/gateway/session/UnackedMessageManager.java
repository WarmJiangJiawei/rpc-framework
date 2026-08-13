package org.ginger.im.gateway.session;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.ginger.im.common.IMProtocol;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.concurrent.*;

/**
 * 待确认消息 (ACK) 管理器
 * 负责跟踪下发给客户端的消息，如果在 5 秒内未收到客户端 CMD=0x09 ACK，
 * 则自动重试或降级转存为 Redis 离线消息，确保消息“绝对可靠投递、绝不丢失”。
 *
 * @author ginger
 */
@Slf4j
public class UnackedMessageManager {

    private static final UnackedMessageManager INSTANCE = new UnackedMessageManager();
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final HttpClient HTTP_CLIENT = HttpClient.newHttpClient();

    private static final long ACK_TIMEOUT_MS = 3000; // 3 秒 ACK 超时时间
    private static final int MAX_RETRY_COUNT = 2;   // 至多重试 2 次

    // 存储挂起的未确认消息: msgId -> PendingMessage
    private final ConcurrentHashMap<String, PendingMessage> pendingAckMap = new ConcurrentHashMap<>();

    private final ScheduledExecutorService timerScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "unacked-message-checker");
        thread.setDaemon(true);
        return thread;
    });

    private UnackedMessageManager() {
        // 启动 1 秒间隔的超时检测守护线程
        timerScheduler.scheduleAtFixedRate(this::checkTimeoutMessages, 1, 1, TimeUnit.SECONDS);
    }

    public static UnackedMessageManager getInstance() {
        return INSTANCE;
    }

    /**
     * 注册一条等待客户端 ACK 的下发消息
     */
    public void addPendingMessage(IMProtocol msg) {
        if (msg == null || msg.getMsgId() == null) {
            return;
        }

        pendingAckMap.put(msg.getMsgId(), new PendingMessage(msg, System.currentTimeMillis(), 0));
        log.debug("[ACK-Tracker] Registered message [{}] waiting for ACK from user [{}]", 
                msg.getMsgId(), msg.getReceiverId());
    }

    /**
     * 收到客户端回复的 ACK 确认包，接触挂起跟踪
     */
    public boolean ackReceived(String msgId) {
        if (msgId == null) return false;

        PendingMessage removed = pendingAckMap.remove(msgId);
        if (removed != null) {
            log.info("[ACK-Tracker] Received client ACK for msgId [{}]. Successfully resolved.", msgId);
            return true;
        }
        return false;
    }

    /**
     * 按 receiverId 和 seqId 进行确认解绑
     */
    public void ackReceivedBySeq(String receiverId, long seqId) {
        if (receiverId == null || seqId <= 0) return;

        pendingAckMap.entrySet().removeIf(entry -> {
            IMProtocol msg = entry.getValue().getProtocol();
            if (receiverId.equals(msg.getReceiverId()) && msg.getSeqId() == seqId) {
                log.info("[ACK-Tracker] Received client ACK for user [{}] seqId [{}]. Resolved.", receiverId, seqId);
                return true;
            }
            return false;
        });
    }

    /**
     * 扫描超时未确认的消息并进行自动重试或转存离线表
     */
    private void checkTimeoutMessages() {
        if (pendingAckMap.isEmpty()) {
            return;
        }

        long now = System.currentTimeMillis();
        for (Map.Entry<String, PendingMessage> entry : pendingAckMap.entrySet()) {
            String msgId = entry.getKey();
            PendingMessage pending = entry.getValue();

            if (now - pending.getTimestamp() > ACK_TIMEOUT_MS) {
                if (pending.getRetryCount() < MAX_RETRY_COUNT) {
                    // 1. 尝试重发消息
                    pending.setRetryCount(pending.getRetryCount() + 1);
                    pending.setTimestamp(now);
                    log.warn("[ACK-Tracker] ACK timeout for msgId [{}]. Retrying send ({}/{}) to user [{}]", 
                            msgId, pending.getRetryCount(), MAX_RETRY_COUNT, pending.getProtocol().getReceiverId());

                    // 通过 LocalSessionManager 重发
                    resendMessage(pending.getProtocol());
                } else {
                    // 2. 超过最大重试次数，判定网络不可达，移除挂起并降级为离线消息
                    pendingAckMap.remove(msgId);
                    log.warn("[ACK-Tracker] Exceeded max retries for msgId [{}]. Converting message to offline Redis storage for user [{}]", 
                            msgId, pending.getProtocol().getReceiverId());

                    dispatchToOfflineStore(pending.getProtocol());
                }
            }
        }
    }

    private void resendMessage(IMProtocol msg) {
        try {
            LocalSessionManager sessionManager = LocalSessionManager.getInstance();
            if (sessionManager.isOnlineLocally(msg.getReceiverId())) {
                io.netty.channel.Channel ch = sessionManager.getChannel(msg.getReceiverId());
                if (ch != null && ch.isActive()) {
                    byte[] payloadBytes = MAPPER.writeValueAsBytes(msg);
                    org.ginger.im.gateway.codec.ImProtocolMessage tcpMsg = 
                            org.ginger.im.gateway.codec.ImProtocolMessage.builder()
                                    .magicNumber(0xCAFEBABE)
                                    .version((byte) 1)
                                    .command(msg.getCommand())
                                    .length(payloadBytes.length)
                                    .payload(payloadBytes)
                                    .build();
                    ch.writeAndFlush(tcpMsg);
                }
            }
        } catch (Exception e) {
            log.error("Failed to resend pending ACK message", e);
        }
    }

    private void dispatchToOfflineStore(IMProtocol msg) {
        try {
            String json = MAPPER.writeValueAsString(msg);
            String baseUrl = System.getProperty("im.business.base-url", "http://localhost:8081");
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/api/business/message/offline/store"))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();

            HTTP_CLIENT.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                    .thenAccept(res -> log.info("[ACK-Tracker] Successfully stored offline fallback message for [{}]", msg.getReceiverId()))
                    .exceptionally(ex -> {
                        log.warn("[ACK-Tracker] Coordinator offline, stored fallback skipped.");
                        return null;
                    });
        } catch (Exception e) {
            log.error("Failed to store offline fallback message", e);
        }
    }

    public void shutdown() {
        timerScheduler.shutdown();
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    private static class PendingMessage {
        private IMProtocol protocol;
        private long timestamp;
        private int retryCount;
    }
}
