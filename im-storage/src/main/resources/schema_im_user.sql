-- =========================================================
-- IM 核心用户表结构 (im_user)
-- =========================================================
CREATE TABLE IF NOT EXISTS `im_user` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
  `user_id` VARCHAR(64) NOT NULL COMMENT '用户唯一账号 ID / 微信号',
  `nickname` VARCHAR(64) DEFAULT NULL COMMENT '用户昵称',
  `avatar` VARCHAR(255) DEFAULT NULL COMMENT '头像 URL',
  `password` VARCHAR(128) NOT NULL COMMENT '加密后的密码密文 (SHA-256(password + salt))',
  `salt` VARCHAR(32) NOT NULL COMMENT '随机密码盐',
  `status` TINYINT DEFAULT 1 COMMENT '账号状态: 1-正常, 0-禁用',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='IM 用户核心表';

-- =========================================================
-- IM 好友关系表结构 (im_friend)
-- =========================================================
CREATE TABLE IF NOT EXISTS `im_friend` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
  `user_id` VARCHAR(64) NOT NULL COMMENT '用户账号',
  `friend_id` VARCHAR(64) NOT NULL COMMENT '好友账号',
  `remark` VARCHAR(64) DEFAULT NULL COMMENT '好友备注名',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '添加好友时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_friend` (`user_id`, `friend_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='IM 好友关系表';

-- =========================================================
-- IM 好友申请与验证记录表 (im_friend_apply)
-- =========================================================
CREATE TABLE IF NOT EXISTS `im_friend_apply` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
  `applicant_id` VARCHAR(64) NOT NULL COMMENT '申请人账号',
  `target_id` VARCHAR(64) NOT NULL COMMENT '被申请人账号',
  `greeting` VARCHAR(255) DEFAULT NULL COMMENT '验证打招呼信息',
  `status` TINYINT NOT NULL DEFAULT 0 COMMENT '处理状态: 0-待处理, 1-已同意, 2-已拒绝',
  `reject_reason` VARCHAR(255) DEFAULT NULL COMMENT '拒绝原因',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '申请时间',
  PRIMARY KEY (`id`),
  KEY `idx_target_id` (`target_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='IM 好友申请与验证记录表';

-- =========================================================
-- IM 消息热表 (im_message_hot)
-- =========================================================
CREATE TABLE IF NOT EXISTS `im_message_hot` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
  `sender_id` VARCHAR(64) NOT NULL COMMENT '发送人 ID',
  `receiver_id` VARCHAR(64) NOT NULL COMMENT '接收人 ID',
  `content` TEXT COMMENT '消息文本内容',
  `msg_type` INT DEFAULT 0 COMMENT '消息类型: 0-文本, 1-图片, 2-语音, 3-已撤回',
  `status` TINYINT DEFAULT 1 COMMENT '状态: 0-发送中, 1-已送达/已读, 2-被拒收, 3-已撤回',
  `created_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发送时间',
  PRIMARY KEY (`id`),
  KEY `idx_sender_receiver` (`sender_id`, `receiver_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='IM 消息热数据表';

-- =========================================================
-- IM 商业级群组主表 (im_group)
-- =========================================================
CREATE TABLE IF NOT EXISTS `im_group` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
  `group_id` VARCHAR(64) NOT NULL COMMENT '群组唯一 ID',
  `group_name` VARCHAR(128) NOT NULL COMMENT '群组名称',
  `avatar` VARCHAR(255) DEFAULT NULL COMMENT '群头像 URL',
  `owner_id` VARCHAR(64) NOT NULL COMMENT '群主账号 ID',
  `announcement` TEXT DEFAULT NULL COMMENT '群公告内容',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_group_id` (`group_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='IM 商业级群组主表';

-- =========================================================
-- IM 商业级群成员表 (im_group_member)
-- =========================================================
CREATE TABLE IF NOT EXISTS `im_group_member` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
  `group_id` VARCHAR(64) NOT NULL COMMENT '群组 ID',
  `user_id` VARCHAR(64) NOT NULL COMMENT '成员账号 ID',
  `role` TINYINT NOT NULL DEFAULT 0 COMMENT '角色: 0-普通成员, 1-管理员, 2-群主',
  `join_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '入群时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_group_user` (`group_id`, `user_id`),
  KEY `idx_group_id` (`group_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='IM 群成员关系表';
