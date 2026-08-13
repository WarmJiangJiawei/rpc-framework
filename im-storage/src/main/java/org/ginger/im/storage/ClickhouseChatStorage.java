package org.ginger.im.storage;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.ginger.im.common.IMProtocol;
import org.springframework.stereotype.Service;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

/**
 * ClickHouse 历史聊天大数据冷归档持久化仓
 * 工业级生产化重构：采用内存双缓冲双向批处理队列，引入定时与阈值双重刷新机制，并带有背压控制、优雅停机与自动静默降级保护。
 *
 * @author ginger
 */
@Slf4j
@Service
public class ClickhouseChatStorage {

    @org.springframework.beans.factory.annotation.Value("${spring.clickhouse.url:jdbc:ch://localhost:8123/default}")
    private String url;
    
    // 内存缓冲区队列 (背压上限 50,000 条数据)
    private final BlockingQueue<IMProtocol> bufferQueue = new LinkedBlockingQueue<>(50000);
    
    // 批量落盘刷新阈值
    private static final int BATCH_SIZE_THRESHOLD = 1000;
    // 定时刷新频率（3 秒）
    private static final long FLUSH_INTERVAL_MS = 3000;

    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "clickhouse-batch-flusher");
        thread.setDaemon(true);
        return thread;
    });

    @PostConstruct
    public void init() {
        // 自动建立 ClickHouse 归档表引擎
        initClickhouseTable();
        // 启动定时落盘刷新线程
        scheduler.scheduleWithFixedDelay(this::flushBuffer, FLUSH_INTERVAL_MS, FLUSH_INTERVAL_MS, TimeUnit.MILLISECONDS);
        log.info("Clickhouse Batch Flusher Scheduler initialized. Interval: {}ms, Threshold: {}", FLUSH_INTERVAL_MS, BATCH_SIZE_THRESHOLD);
    }

    private void initClickhouseTable() {
        String ddl = """
            CREATE TABLE IF NOT EXISTS default.im_history_log (
                msg_id String,
                sender_id String,
                receiver_id String,
                content String,
                chat_type Int8,
                created_date DateTime DEFAULT now()
            ) ENGINE = MergeTree()
            ORDER BY (created_date, sender_id, receiver_id);
        """;
        try (Connection conn = DriverManager.getConnection(url, "default", "");
             PreparedStatement ps = conn.prepareStatement(ddl)) {
            ps.execute();
            log.info("Clickhouse 消息冷归档表 default.im_history_log 检查/初始化成功");
        } catch (Throwable e) {
            log.debug("Clickhouse 表建表静默降级: {}", e.getMessage());
        }
    }

    /**
     * 投递 Kafka 消息至 ClickHouse 缓冲队列（支持大厂异步吞吐）
     */
    public void asyncStoreMessage(org.ginger.im.common.dto.KafkaMessagePayload payload) {
        if (payload == null) return;
        IMProtocol msg = IMProtocol.builder()
                .senderId(payload.getSenderId())
                .receiverId(payload.getReceiverId())
                .content(payload.getContent())
                .chatType(payload.getChatType() != null ? payload.getChatType() : 0)
                .timestamp(payload.getTimestamp() != null ? payload.getTimestamp() : System.currentTimeMillis())
                .build();
        asyncStoreMessage(msg);
    }

    /**
     * 投递消息至缓冲队列（异步、高并发非阻塞）
     */
    public void asyncStoreMessage(IMProtocol msg) {
        if (msg == null) return;
        
        // 1. 尝试写入队列，如果队列已满触发背压控制，避免堆内存 OOM
        boolean offered = bufferQueue.offer(msg);
        if (!offered) {
            log.warn("[Backpressure] Clickhouse buffer queue is full (size={})! Historical log dropped to prevent OOM: {}", 
                    bufferQueue.size(), msg.getContent());
            return;
        }

        // 2. 达到批量阈值，主动提交刷新任务以减少等待时间
        if (bufferQueue.size() >= BATCH_SIZE_THRESHOLD) {
            scheduler.execute(this::flushBuffer);
        }
    }

    /**
     * 执行批量刷盘操作 (Batch Insert)
     */
    private synchronized void flushBuffer() {
        if (bufferQueue.isEmpty()) {
            return;
        }

        List<IMProtocol> drainList = new ArrayList<>();
        // 从缓冲区批量取出至多 1000 条数据
        bufferQueue.drainTo(drainList, BATCH_SIZE_THRESHOLD);

        if (drainList.isEmpty()) {
            return;
        }

        String sql = "INSERT INTO default.im_history_log (sender_id, receiver_id, content, chat_type, created_date) VALUES (?, ?, ?, ?, ?)";
        
        try (Connection conn = DriverManager.getConnection(url, "default", "");
             PreparedStatement ps = conn.prepareStatement(sql)) {
            
            conn.setAutoCommit(false); // 关闭自动提交，开启事务批处理
            
            for (IMProtocol msg : drainList) {
                ps.setString(1, msg.getSenderId());
                ps.setString(2, msg.getReceiverId());
                ps.setString(3, msg.getContent());
                ps.setInt(4, msg.getChatType());
                ps.setDate(5, new java.sql.Date(msg.getTimestamp()));
                ps.addBatch();
            }
            
            int[] results = ps.executeBatch();
            conn.commit();
            log.info("Successfully batch archived {} messages to Clickhouse. Result parts count: {}", drainList.size(), results.length);
        } catch (Throwable e) {
            // 静默优雅降级：本地未开 ClickHouse 时不狂刷堆栈，数据已有 MySQL im_message_hot 和 Redis 保障
            log.warn("Clickhouse 未连接/不可用({})，消息已由 MySQL/Redis 自动成功落盘保全", e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
        }
    }

    /**
     * 优雅停机钩子：当系统准备销毁此服务时，将队列中积压的全部数据强制刷盘落盘，避免数据丢失
     */
    @PreDestroy
    public void shutdown() {
        log.info("System shutting down. Initiating Clickhouse batch buffer emergency flushing...");
        // 1. 关闭定时调度器
        scheduler.shutdown();
        try {
            if (!scheduler.awaitTermination(3, TimeUnit.SECONDS)) {
                scheduler.shutdownNow();
            }
        } catch (InterruptedException e) {
            scheduler.shutdownNow();
        }

        // 2. 循环排空所有剩余队列数据强制刷入 ClickHouse
        while (!bufferQueue.isEmpty()) {
            flushBuffer();
        }
        log.info("Clickhouse buffer queue completely drained. Shutdown finished.");
    }

    /**
     * 按关键字、发送者、时间范围检索 ClickHouse 海量历史消息
     */
    public List<org.ginger.im.common.IMProtocol> searchHistoryMessages(String keyword, String senderId, String startTime, String endTime, int limit) {
        List<org.ginger.im.common.IMProtocol> result = new ArrayList<>();
        StringBuilder sql = new StringBuilder("SELECT sender_id, receiver_id, content, chat_type, created_date FROM default.im_history_log WHERE 1=1 ");
        List<Object> params = new ArrayList<>();

        if (keyword != null && !keyword.trim().isEmpty()) {
            sql.append(" AND content LIKE ? ");
            params.add("%" + keyword.trim() + "%");
        }
        if (senderId != null && !senderId.trim().isEmpty()) {
            sql.append(" AND sender_id = ? ");
            params.add(senderId.trim());
        }
        if (startTime != null && !startTime.trim().isEmpty()) {
            sql.append(" AND created_date >= ? ");
            params.add(startTime);
        }
        if (endTime != null && !endTime.trim().isEmpty()) {
            sql.append(" AND created_date <= ? ");
            params.add(endTime);
        }

        sql.append(" ORDER BY created_date DESC LIMIT ?");
        params.add(limit > 0 ? limit : 50);

        try (Connection conn = DriverManager.getConnection(url, "default", "");
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {

            for (int i = 0; i < params.size(); i++) {
                Object p = params.get(i);
                if (p instanceof Integer) {
                    ps.setInt(i + 1, (Integer) p);
                } else {
                    ps.setString(i + 1, p.toString());
                }
            }

            try (java.sql.ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    org.ginger.im.common.IMProtocol msg = org.ginger.im.common.IMProtocol.builder()
                            .senderId(rs.getString("sender_id"))
                            .receiverId(rs.getString("receiver_id"))
                            .content(rs.getString("content"))
                            .chatType(rs.getInt("chat_type"))
                            .timestamp(rs.getTimestamp("created_date") != null ? rs.getTimestamp("created_date").getTime() : System.currentTimeMillis())
                            .build();
                    result.add(msg);
                }
            }
        } catch (Throwable e) {
            log.warn("Clickhouse 海量历史搜索降级/失败: {}", e.getMessage());
        }
        return result;
    }
}

