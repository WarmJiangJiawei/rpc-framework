package org.ginger.im.admin;

import lombok.extern.slf4j.Slf4j;
import org.ginger.im.risk.engine.GroovyEngineManager;
import org.ginger.im.storage.entity.*;
import org.ginger.im.storage.repository.*;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.Bean;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;
import java.util.List;
import java.util.Optional;

@Slf4j
@SpringBootApplication(scanBasePackages = {"org.ginger.im"})
@EntityScan(basePackages = {"org.ginger.im.storage.entity"})
@EnableJpaRepositories(basePackages = {"org.ginger.im.storage.repository"})
@org.springframework.cloud.client.discovery.EnableDiscoveryClient
public class ImAdminBackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(ImAdminBackendApplication.class, args);
        log.info("==========================================================");
        log.info("   Ginger IM 管理后台 (im-admin-backend) 成功启动端口: 8085   ");
        log.info("==========================================================");
    }

    @Bean
    @Transactional
    public CommandLineRunner initAdminDatabase(
            JdbcTemplate jdbcTemplate,
            AdminUserRepository adminUserRepository,
            AdminRoleRepository adminRoleRepository,
            AdminMenuRepository adminMenuRepository,
            AdminRoleMenuRepository adminRoleMenuRepository,
            GroovyRuleRepository groovyRuleRepository,
            StickerPackRepository stickerPackRepository,
            StickerItemRepository stickerItemRepository,
            UserStickerPackRepository userStickerPackRepository) {
        return args -> {
            try {
                log.info("[AdminInit] 校验管理后台 RBAC 表结构与初始化基础元数据...");

                // 1. 自动建表 admin_user
                jdbcTemplate.execute("""
                    CREATE TABLE IF NOT EXISTS admin_user (
                        id BIGINT AUTO_INCREMENT PRIMARY KEY,
                        username VARCHAR(50) NOT NULL UNIQUE,
                        password VARCHAR(100) NOT NULL,
                        nickname VARCHAR(50),
                        role VARCHAR(50) DEFAULT 'SUPER_ADMIN',
                        status INT DEFAULT 1,
                        last_login_time DATETIME,
                        created_time DATETIME DEFAULT CURRENT_TIMESTAMP
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
                """);

                // 2. 自动建表 admin_role
                jdbcTemplate.execute("""
                    CREATE TABLE IF NOT EXISTS admin_role (
                        id BIGINT AUTO_INCREMENT PRIMARY KEY,
                        role_code VARCHAR(50) NOT NULL UNIQUE,
                        role_name VARCHAR(50) NOT NULL,
                        description VARCHAR(255),
                        status INT DEFAULT 1,
                        created_time DATETIME DEFAULT CURRENT_TIMESTAMP
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
                """);

                // 3. 自动建表 admin_menu
                jdbcTemplate.execute("""
                    CREATE TABLE IF NOT EXISTS admin_menu (
                        id BIGINT AUTO_INCREMENT PRIMARY KEY,
                        parent_id BIGINT DEFAULT 0,
                        title VARCHAR(50) NOT NULL,
                        path VARCHAR(100),
                        component VARCHAR(100),
                        perm_code VARCHAR(50),
                        menu_type INT DEFAULT 1,
                        sort_order INT DEFAULT 0,
                        created_time DATETIME DEFAULT CURRENT_TIMESTAMP
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
                """);

                // 4. 自动建表 admin_role_menu
                jdbcTemplate.execute("""
                    CREATE TABLE IF NOT EXISTS admin_role_menu (
                        id BIGINT AUTO_INCREMENT PRIMARY KEY,
                        role_id BIGINT NOT NULL,
                        menu_id BIGINT NOT NULL
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
                """);

                // 5. 自动建表 admin_login_log
                jdbcTemplate.execute("""
                    CREATE TABLE IF NOT EXISTS admin_login_log (
                        id BIGINT AUTO_INCREMENT PRIMARY KEY,
                        username VARCHAR(50) NOT NULL,
                        ip_address VARCHAR(50),
                        status INT DEFAULT 1,
                        message VARCHAR(255),
                        created_time DATETIME DEFAULT CURRENT_TIMESTAMP
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
                """);

                // 6. 自动建表 im_groovy_rule 与 im_groovy_rule_version
                jdbcTemplate.execute("""
                    CREATE TABLE IF NOT EXISTS im_groovy_rule (
                        id BIGINT AUTO_INCREMENT PRIMARY KEY,
                        rule_key VARCHAR(64) NOT NULL UNIQUE,
                        rule_name VARCHAR(64) NOT NULL,
                        description VARCHAR(255),
                        script_content TEXT NOT NULL,
                        version VARCHAR(32) DEFAULT 'v1.0.0',
                        action_type VARCHAR(32) DEFAULT 'REJECT',
                        priority INT DEFAULT 1,
                        hit_count BIGINT DEFAULT 0,
                        status INT DEFAULT 1,
                        created_time DATETIME DEFAULT CURRENT_TIMESTAMP,
                        update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
                """);

                jdbcTemplate.execute("""
                    CREATE TABLE IF NOT EXISTS im_groovy_rule_version (
                        id BIGINT AUTO_INCREMENT PRIMARY KEY,
                        rule_key VARCHAR(64) NOT NULL,
                        version VARCHAR(32) NOT NULL,
                        operator VARCHAR(64) DEFAULT 'admin',
                        script_content TEXT NOT NULL,
                        change_log VARCHAR(255),
                        created_time DATETIME DEFAULT CURRENT_TIMESTAMP
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
                """);

                // 7. 自动建表 表情包管理三元组 (im_sticker_pack, im_sticker_item, im_user_sticker_pack)
                jdbcTemplate.execute("""
                    CREATE TABLE IF NOT EXISTS im_sticker_pack (
                        id BIGINT AUTO_INCREMENT PRIMARY KEY,
                        pack_key VARCHAR(64) NOT NULL UNIQUE,
                        pack_name VARCHAR(64) NOT NULL,
                        cover_url VARCHAR(512),
                        pack_type INT DEFAULT 0,
                        status INT DEFAULT 1,
                        sort_order INT DEFAULT 0,
                        create_time DATETIME DEFAULT CURRENT_TIMESTAMP
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
                """);

                jdbcTemplate.execute("""
                    CREATE TABLE IF NOT EXISTS im_sticker_item (
                        id BIGINT AUTO_INCREMENT PRIMARY KEY,
                        pack_id BIGINT NOT NULL,
                        title VARCHAR(64),
                        img_url VARCHAR(512) NOT NULL,
                        sort_order INT DEFAULT 0,
                        create_time DATETIME DEFAULT CURRENT_TIMESTAMP
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
                """);

                jdbcTemplate.execute("""
                    CREATE TABLE IF NOT EXISTS im_user_sticker_pack (
                        id BIGINT AUTO_INCREMENT PRIMARY KEY,
                        user_id VARCHAR(64) NOT NULL,
                        pack_id BIGINT NOT NULL,
                        create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
                        UNIQUE KEY idx_user_pack (user_id, pack_id)
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
                """);

                // 8. 补全表情包管理菜单节点至 admin_menu
                if (!adminMenuRepository.existsByPermCode("im:sticker:view")) {
                    log.info("[AdminInit] 补全表情包与图片资产管理菜单节点...");
                    List<AdminMenuEntity> rootMenus = adminMenuRepository.findByParentIdOrderBySortOrderAsc(0L);
                    AdminMenuEntity imGroup = null;
                    for (AdminMenuEntity r : rootMenus) {
                        if ("im:module".equals(r.getPermCode()) || r.getTitle().contains("IM")) {
                            imGroup = r;
                            break;
                        }
                    }
                    if (imGroup != null) {
                        AdminMenuEntity stickerMenu = adminMenuRepository.save(AdminMenuEntity.builder()
                                .parentId(imGroup.getId())
                                .title("表情包与媒体资产")
                                .path("stickers")
                                .permCode("im:sticker:view")
                                .menuType(1)
                                .sortOrder(4)
                                .createdTime(new Date())
                                .build());

                        Optional<AdminRoleEntity> superAdminRole = adminRoleRepository.findByRoleCode("SUPER_ADMIN");
                        superAdminRole.ifPresent(adminRoleEntity -> adminRoleMenuRepository.save(AdminRoleMenuEntity.builder()
                                .roleId(adminRoleEntity.getId())
                                .menuId(stickerMenu.getId())
                                .build()));
                    }
                }

                // 9. 预置基础表情包数据 (通用全局 vs 特定专属)
                initDefaultStickerPacks(stickerPackRepository, stickerItemRepository, userStickerPackRepository);

                // 10. 预置多维度合规风控规则
                initEnterpriseRules(groovyRuleRepository);

                // 11. 补全默认超级管理员账号 admin / admin123
                if (!adminUserRepository.existsByUsername("admin")) {
                    adminUserRepository.save(AdminUserEntity.builder()
                            .username("admin")
                            .password("admin123")
                            .nickname("超级管理员")
                            .role("SUPER_ADMIN")
                            .status(1)
                            .createdTime(new Date())
                            .build());
                    log.info("[AdminInit] 默认超级管理员创建成功 -> 账号: admin , 密码: admin123");
                }
            } catch (Exception e) {
                log.error("[AdminInit] 初始化 RBAC 数据架构异常: {}", e.getMessage(), e);
            }
        };
    }

    private void initDefaultStickerPacks(
            StickerPackRepository packRepo,
            StickerItemRepository itemRepo,
            UserStickerPackRepository userPackRepo) {
        
        // 1. 通用全局表情包：阿柴与阿呆
        if (!packRepo.existsById(1L) && !packRepo.findByPackKey("doge_pack").isPresent()) {
            StickerPackEntity pack1 = packRepo.save(StickerPackEntity.builder()
                    .packKey("doge_pack")
                    .packName("阿柴萌趣通用表情包")
                    .coverUrl("https://api.dicebear.com/7.x/bottts/svg?seed=doge")
                    .packType(0) // 全员通用
                    .status(1)
                    .sortOrder(1)
                    .build());

            itemRepo.save(StickerItemEntity.builder().packId(pack1.getId()).title("狗头吃瓜").imgUrl("https://api.dicebear.com/7.x/bottts/svg?seed=doge1").sortOrder(1).build());
            itemRepo.save(StickerItemEntity.builder().packId(pack1.getId()).title("赞同点赞").imgUrl("https://api.dicebear.com/7.x/bottts/svg?seed=doge2").sortOrder(2).build());
            itemRepo.save(StickerItemEntity.builder().packId(pack1.getId()).title("流汗黄豆").imgUrl("https://api.dicebear.com/7.x/bottts/svg?seed=doge3").sortOrder(3).build());
            itemRepo.save(StickerItemEntity.builder().packId(pack1.getId()).title("摸头绝绝子").imgUrl("https://api.dicebear.com/7.x/bottts/svg?seed=doge4").sortOrder(4).build());
            log.info("[AdminInit] 预置通用表情包专辑: 阿柴萌趣通用表情包");
        }

        // 2. 特定用户专属表情包：尊贵 VIP 专属黑金贴纸包 (授权给 user01)
        if (!packRepo.findByPackKey("vip_custom_pack").isPresent()) {
            StickerPackEntity pack2 = packRepo.save(StickerPackEntity.builder()
                    .packKey("vip_custom_pack")
                    .packName("尊贵 VIP 专属黑金贴纸包")
                    .coverUrl("https://api.dicebear.com/7.x/identicon/svg?seed=vip")
                    .packType(1) // 特定用户专属
                    .status(1)
                    .sortOrder(2)
                    .build());

            itemRepo.save(StickerItemEntity.builder().packId(pack2.getId()).title("VIP 皇冠").imgUrl("https://api.dicebear.com/7.x/identicon/svg?seed=vip1").sortOrder(1).build());
            itemRepo.save(StickerItemEntity.builder().packId(pack2.getId()).title("VIP 钻石发光").imgUrl("https://api.dicebear.com/7.x/identicon/svg?seed=vip2").sortOrder(2).build());

            // 授权给特定用户 user01
            userPackRepo.save(UserStickerPackEntity.builder().userId("user01").packId(pack2.getId()).build());
            log.info("[AdminInit] 预置特定用户专属表情包: 尊贵 VIP 专属黑金贴纸包 -> 授权用户: user01");
        }
    }

    private void initEnterpriseRules(GroovyRuleRepository groovyRuleRepository) {
        if (!groovyRuleRepository.existsByRuleKey("pornFilterRule")) {
            String script = """
                class PornFilterRule {
                    boolean evaluate(String text) {
                        if (text == null || text.trim().isEmpty()) return true;
                        def keywords = ["色情", "淫秽", "看片", "约炮", "同城夜约", "裸聊", "成人视频"];
                        for (kw in keywords) {
                            if (text.contains(kw)) return false;
                        }
                        return true;
                    }
                }
            """.trim();
            GroovyRuleEntity r = GroovyRuleEntity.builder()
                    .ruleKey("pornFilterRule")
                    .ruleName("色情与低俗违法内容动态过滤规则")
                    .description("严密核查涉嫌色情、淫秽、导流低俗信息的文本")
                    .scriptContent(script)
                    .version("v1.0.0")
                    .actionType("REJECT")
                    .priority(1)
                    .hitCount(0L)
                    .status(1)
                    .build();
            groovyRuleRepository.save(r);
            GroovyEngineManager.getInstance().reloadRule("pornFilterRule", script);
        }

        if (!groovyRuleRepository.existsByRuleKey("violenceFilterRule")) {
            String script = """
                class ViolenceFilterRule {
                    boolean evaluate(String text) {
                        if (text == null || text.trim().isEmpty()) return true;
                        def keywords = ["枪支", "弹药", "毒品", "买卖器官", "炸药", "杀手", "冰毒", "黑枪"];
                        for (kw in keywords) {
                            if (text.contains(kw)) return false;
                        }
                        return true;
                    }
                }
            """.trim();
            GroovyRuleEntity r = GroovyRuleEntity.builder()
                    .ruleKey("violenceFilterRule")
                    .ruleName("暴力违禁品与违规交易过滤规则")
                    .description("拦截涉枪涉毒、暴力恐怖、非法物品买卖违规词汇")
                    .scriptContent(script)
                    .version("v1.0.0")
                    .actionType("REJECT")
                    .priority(2)
                    .hitCount(0L)
                    .status(1)
                    .build();
            groovyRuleRepository.save(r);
            GroovyEngineManager.getInstance().reloadRule("violenceFilterRule", script);
        }

        if (!groovyRuleRepository.existsByRuleKey("politicalAuditRule")) {
            String script = """
                class PoliticalAuditRule {
                    boolean evaluate(String text) {
                        if (text == null || text.trim().isEmpty()) return true;
                        def keywords = ["反动", "颠覆", "邪教", "煽动", "非法集会"];
                        for (kw in keywords) {
                            if (text.contains(kw)) return false;
                        }
                        return true;
                    }
                }
            """.trim();
            GroovyRuleEntity r = GroovyRuleEntity.builder()
                    .ruleKey("politicalAuditRule")
                    .ruleName("政治敏感词与合规红线审计规则")
                    .description("严控政治敏感词汇与国家合规安全红线")
                    .scriptContent(script)
                    .version("v1.0.0")
                    .actionType("REJECT")
                    .priority(3)
                    .hitCount(0L)
                    .status(1)
                    .build();
            groovyRuleRepository.save(r);
            GroovyEngineManager.getInstance().reloadRule("politicalAuditRule", script);
        }

        if (!groovyRuleRepository.existsByRuleKey("fraudFilterRule")) {
            String script = """
                class FraudFilterRule {
                    boolean evaluate(String text) {
                        if (text == null || text.trim().isEmpty()) return true;
                        def keywords = ["外挂", "博彩", "兼职刷单", "私下交易", "代刷", "网贷", "绝密特价"];
                        for (kw in keywords) {
                            if (text.contains(kw)) return false;
                        }
                        return true;
                    }
                }
            """.trim();
            GroovyRuleEntity r = GroovyRuleEntity.builder()
                    .ruleKey("fraudFilterRule")
                    .ruleName("电信诈骗与黑灰产兼职过滤规则")
                    .description("防范黑产博彩、刷单兼职、导流诈骗等风险词汇")
                    .scriptContent(script)
                    .version("v1.0.0")
                    .actionType("REJECT")
                    .priority(4)
                    .hitCount(0L)
                    .status(1)
                    .build();
            groovyRuleRepository.save(r);
            GroovyEngineManager.getInstance().reloadRule("fraudFilterRule", script);
        }
    }
}
