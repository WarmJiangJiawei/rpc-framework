package org.ginger.im.server.db;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import jakarta.annotation.PostConstruct;
import java.sql.Connection;
import java.sql.Statement;

/**
 * 数据库表自动检查与初始化组件 (基于 Spring Boot DataSource)
 *
 * @author ginger
 */
@Component
public class DatabaseInitializer {
    private static final Logger log = LoggerFactory.getLogger(DatabaseInitializer.class);

    @Autowired
    private DataSource dataSource;

    @PostConstruct
    public void init() {
        String[] ddls = {
            "CREATE TABLE IF NOT EXISTS `im_user` (" +
            "  `user_id` VARCHAR(64) NOT NULL," +
            "  `username` VARCHAR(64) NOT NULL," +
            "  `password` VARCHAR(128) NOT NULL," +
            "  `avatar` VARCHAR(32) DEFAULT '🐱'," +
            "  `created_time` TIMESTAMP DEFAULT CURRENT_TIMESTAMP," +
            "  PRIMARY KEY (`user_id`)" +
            ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;",

            "CREATE TABLE IF NOT EXISTS `im_friend` (" +
            "  `id` BIGINT AUTO_INCREMENT PRIMARY KEY," +
            "  `user_id` VARCHAR(64) NOT NULL," +
            "  `friend_id` VARCHAR(64) NOT NULL," +
            "  `status` INT DEFAULT 1," +
            "  `created_time` TIMESTAMP DEFAULT CURRENT_TIMESTAMP," +
            "  UNIQUE KEY `uniq_friend` (`user_id`, `friend_id`)" +
            ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;",

            "CREATE TABLE IF NOT EXISTS `im_group` (" +
            "  `group_id` VARCHAR(64) NOT NULL," +
            "  `group_name` VARCHAR(128) NOT NULL," +
            "  `owner_id` VARCHAR(64) NOT NULL," +
            "  `created_time` TIMESTAMP DEFAULT CURRENT_TIMESTAMP," +
            "  PRIMARY KEY (`group_id`)" +
            ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;",

            "CREATE TABLE IF NOT EXISTS `im_group_member` (" +
            "  `id` BIGINT AUTO_INCREMENT PRIMARY KEY," +
            "  `group_id` VARCHAR(64) NOT NULL," +
            "  `user_id` VARCHAR(64) NOT NULL," +
            "  `joined_time` TIMESTAMP DEFAULT CURRENT_TIMESTAMP," +
            "  UNIQUE KEY `uniq_member` (`group_id`, `user_id`)" +
            ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;",

            "CREATE TABLE IF NOT EXISTS `im_chat_message` (" +
            "  `id` BIGINT AUTO_INCREMENT PRIMARY KEY," +
            "  `from_user_id` VARCHAR(64) NOT NULL," +
            "  `to_user_id` VARCHAR(64) NOT NULL," +
            "  `message` LONGTEXT NOT NULL," +
            "  `msg_type` INT DEFAULT 0," +
            "  `created_time` TIMESTAMP DEFAULT CURRENT_TIMESTAMP" +
            ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;",

            "CREATE TABLE IF NOT EXISTS `im_group_message` (" +
            "  `id` BIGINT AUTO_INCREMENT PRIMARY KEY," +
            "  `from_user_id` VARCHAR(64) NOT NULL," +
            "  `to_group_id` VARCHAR(64) NOT NULL," +
            "  `message` LONGTEXT NOT NULL," +
            "  `msg_type` INT DEFAULT 0," +
            "  `created_time` TIMESTAMP DEFAULT CURRENT_TIMESTAMP" +
            ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;"
        };

        try (Connection conn = dataSource.getConnection(); Statement stmt = conn.createStatement()) {
            for (String ddl : ddls) {
                stmt.execute(ddl);
            }
            
            // 动态增加用户画像字段，通过独立捕获异常以规避字段已存在时的报错
            try {
                stmt.execute("ALTER TABLE `im_user` ADD COLUMN `signature` VARCHAR(256) DEFAULT NULL;");
            } catch (Exception ignored) {}
            try {
                stmt.execute("ALTER TABLE `im_user` ADD COLUMN `gender` INT DEFAULT 0;");
            } catch (Exception ignored) {}
            try {
                stmt.execute("ALTER TABLE `im_user` ADD COLUMN `email` VARCHAR(128) DEFAULT NULL;");
            } catch (Exception ignored) {}
            try {
                stmt.execute("ALTER TABLE `im_user` ADD COLUMN `mobile` VARCHAR(32) DEFAULT NULL;");
            } catch (Exception ignored) {}

            log.info("MySQL tables check & auto-initialization finished successfully using Spring DataSource.");
        } catch (Exception e) {
            log.error("Failed to auto-initialize MySQL tables using Spring DataSource!", e);
        }
    }
}
