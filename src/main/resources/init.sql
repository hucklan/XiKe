-- ============================================================
-- 析客 Xike · 智能AI文档提取平台
-- 数据库初始化脚本
-- 适用数据库：MySQL 8.0+
-- ============================================================

CREATE DATABASE IF NOT EXISTS media_matrix
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_unicode_ci;
USE media_matrix;

-- ============================================================
-- 1. 文档切片表
-- ============================================================
DROP TABLE IF EXISTS tb_document_chunk;
CREATE TABLE tb_document_chunk (
    id             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    doc_id         VARCHAR(36)  NOT NULL                COMMENT '文档唯一标识(UUID)',
    file_name      VARCHAR(255) NOT NULL                COMMENT '原始文件名',
    file_size_mb   DOUBLE       DEFAULT 0               COMMENT '文件大小(MB)',
    page_num       INT          DEFAULT 1               COMMENT '切片序号(从1开始)',
    chunk_content  MEDIUMTEXT                            COMMENT '切片文本内容',
    user_id        BIGINT       DEFAULT NULL             COMMENT '上传用户ID（NULL=游客）',
    create_time    DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',

    PRIMARY KEY (id),
    INDEX idx_doc_id (doc_id),
    INDEX idx_file_name (file_name),
    INDEX idx_chunk_user (user_id),
    FULLTEXT INDEX ft_chunk_content (chunk_content) WITH PARSER ngram
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='文档切片表';


-- ============================================================
-- 2. Token 用量审计日志表
-- ============================================================
DROP TABLE IF EXISTS tb_token_usage_log;
CREATE TABLE tb_token_usage_log (
    id                 BIGINT   NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id            BIGINT   DEFAULT NULL             COMMENT '用户ID（NULL=游客）',
    model_name         VARCHAR(64)  DEFAULT 'deepseek-chat' COMMENT '模型名称',
    prompt_tokens      INT      DEFAULT 0                COMMENT '提示词 Token 数',
    completion_tokens  INT      DEFAULT 0                COMMENT '补全 Token 数',
    total_tokens       INT      DEFAULT 0                COMMENT '本次总 Token 数',
    accumulated_tokens INT      DEFAULT 0                COMMENT '历史累计 Token 数',
    response_time_ms   BIGINT   DEFAULT 0                COMMENT 'API 响应耗时(ms)',
    create_time        DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',

    PRIMARY KEY (id),
    INDEX idx_user_id (user_id),
    INDEX idx_create_time (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='Token 用量审计日志表';


-- ============================================================
-- 3. 用户表
-- ============================================================
DROP TABLE IF EXISTS tb_user;
CREATE TABLE tb_user (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '用户ID',
    username      VARCHAR(64)  NOT NULL                COMMENT '用户名',
    email         VARCHAR(128) DEFAULT NULL             COMMENT '邮箱',
    password_hash VARCHAR(128) NOT NULL                COMMENT 'SHA-256 密码哈希',
    created_at    DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '注册时间',

    PRIMARY KEY (id),
    UNIQUE INDEX uk_username (username),
    UNIQUE INDEX uk_email (email)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='用户表';


-- ============================================================
-- 4. 订阅套餐表
-- ============================================================
DROP TABLE IF EXISTS tb_subscription_plan;
CREATE TABLE tb_subscription_plan (
    id               INT            NOT NULL AUTO_INCREMENT COMMENT '套餐ID',
    name             VARCHAR(64)    NOT NULL                COMMENT '套餐名称',
    price            DECIMAL(10,2)  NOT NULL DEFAULT 0      COMMENT '价格(元)',
    extraction_quota INT            NOT NULL DEFAULT 0      COMMENT '提取次数配额',
    validity_days    INT            NOT NULL DEFAULT 7      COMMENT '有效期(天)',
    sort_order       INT            DEFAULT 1               COMMENT '排序序号',

    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='订阅套餐表';

INSERT INTO tb_subscription_plan (id, name, price, extraction_quota, validity_days, sort_order) VALUES
  (1, '体验单次包', 4.90,  100,  7,  1),
  (2, '标准月卡',   19.90, 1200, 30, 2),
  (3, '高级专业版', 39.90, 3000, 30, 3)
ON DUPLICATE KEY UPDATE
  name = VALUES(name), price = VALUES(price),
  extraction_quota = VALUES(extraction_quota),
  validity_days = VALUES(validity_days), sort_order = VALUES(sort_order);


-- ============================================================
-- 5. 用户订阅记录表
-- ============================================================
DROP TABLE IF EXISTS tb_user_subscription;
CREATE TABLE tb_user_subscription (
    id              BIGINT   NOT NULL AUTO_INCREMENT COMMENT '记录ID',
    user_id         BIGINT   NOT NULL                COMMENT '用户ID',
    plan_id         INT      NOT NULL                COMMENT '套餐ID',
    remaining_quota INT      NOT NULL DEFAULT 0      COMMENT '剩余提取次数',
    expires_at      DATETIME NOT NULL                COMMENT '到期时间',
    created_at      DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '购买时间',

    PRIMARY KEY (id),
    INDEX idx_user_id (user_id),
    INDEX idx_user_expire (user_id, expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='用户订阅记录表';


-- ============================================================
-- 6. 邮箱验证码表
-- ============================================================
DROP TABLE IF EXISTS tb_email_verification;
CREATE TABLE tb_email_verification (
    id               BIGINT       NOT NULL AUTO_INCREMENT COMMENT '记录ID',
    email            VARCHAR(128) NOT NULL                COMMENT '邮箱地址',
    code             VARCHAR(10)  NOT NULL                COMMENT '验证码',
    expires_at       DATETIME     NOT NULL                COMMENT '过期时间',
    used             TINYINT(1)   DEFAULT 0               COMMENT '是否已使用',
    send_count_today INT          DEFAULT 0               COMMENT '该邮箱当日发送次数',
    last_send_at     DATETIME     DEFAULT NULL             COMMENT '最近一次发送时间',
    ip_address       VARCHAR(64)  DEFAULT NULL             COMMENT '发送时客户端IP',
    created_at       DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',

    PRIMARY KEY (id),
    INDEX idx_email (email),
    INDEX idx_email_used (email, used, expires_at),
    INDEX idx_ip_date (ip_address, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='邮箱验证码表 - 存储验证码与发送频率记录';


-- ============================================================
-- 7. 用户反馈表
-- ============================================================
DROP TABLE IF EXISTS tb_feedback;
CREATE TABLE tb_feedback (
    id         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '反馈ID',
    user_id    BIGINT       DEFAULT NULL             COMMENT '用户ID（NULL=匿名）',
    content    TEXT         NOT NULL                COMMENT '反馈内容',
    contact    VARCHAR(128) DEFAULT NULL             COMMENT '联系方式（邮箱/微信等）',
    created_at DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '提交时间',

    PRIMARY KEY (id),
    INDEX idx_user_id (user_id),
    INDEX idx_created_at (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='用户反馈表';


-- ============================================================
-- 8. 兑换码表
-- ============================================================
DROP TABLE IF EXISTS tb_redeem_code;
CREATE TABLE tb_redeem_code (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '兑换码ID',
    code        VARCHAR(20)  NOT NULL                COMMENT '兑换码（如 XK-A3F9-2B7E-8D1C）',
    plan_id     INT          NOT NULL                COMMENT '对应套餐ID',
    batch_id    VARCHAR(36)  DEFAULT NULL             COMMENT '批次号（UUID）',
    status      TINYINT      NOT NULL DEFAULT 0      COMMENT '0=未使用 1=已使用 2=已作废',
    used_by     BIGINT       DEFAULT NULL             COMMENT '使用者用户ID',
    used_at     DATETIME     DEFAULT NULL             COMMENT '使用时间',
    created_at  DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '生成时间',

    PRIMARY KEY (id),
    UNIQUE INDEX uk_code (code),
    INDEX idx_batch_id (batch_id),
    INDEX idx_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='兑换码表';


-- ============================================================
-- 9. 管理员标记（init-db 时自动设置）
-- ============================================================
ALTER TABLE tb_user ADD COLUMN is_admin TINYINT DEFAULT 0 COMMENT '是否管理员（0=否 1=是）';
UPDATE tb_user SET is_admin = 1 WHERE id = 1;
