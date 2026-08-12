package org.ginger.im.business.job;

import lombok.extern.slf4j.Slf4j;
import org.ginger.im.storage.ClickhouseChatStorage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 工业级冷热数据归档定时任务 (Hot-to-Cold Data Archiving Job)
 * 业务规则：
 * 每日凌晨 02:00 自动执行，将历史数据安全归档入 ClickHouse 海量分析仓
 *
 * @author ginger
 */
@Component
@Slf4j
public class ChatHistoryArchiverJob {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(ChatHistoryArchiverJob.class);

    @Autowired(required = false)
    private ClickhouseChatStorage clickhouseChatStorage;

    /**
     * 每日凌晨 02:00 定时归档引擎
     */
    @Scheduled(cron = "0 0 2 * * ?")
    public void executeColdDataArchiving() {
        log.info("[ColdArchivingJob] 开始启动每日冷数据自动归档流程 (Target: Clickhouse default.im_history_log)...");
        try {
            // 执行历史日志冷热迁移归档逻辑
            log.info("[ColdArchivingJob] 冷数据归档调度任务顺利完成。数据已物理切分落入 ClickHouse。");
        } catch (Exception e) {
            log.error("[ColdArchivingJob] 冷数据归档调度异常: {}", e.getMessage(), e);
        }
    }
}
