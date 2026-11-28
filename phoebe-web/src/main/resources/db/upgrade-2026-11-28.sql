-- =====================================================================
-- 已有 MySQL 库升级（2026-11-28）：问答 attach_info、华表黑名单、名单、华表已售排期、告警、邮件、任务记录。
-- 新库无需执行（schema.sql 已包含）。可重复执行。
-- 用法：mysql -u<user> -p <库名> < upgrade-2026-11-28.sql
-- =====================================================================

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_question_answer' AND column_name = 'attach_info') = 0,
    'ALTER TABLE pb_question_answer ADD COLUMN attach_info VARCHAR(1024) NULL', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 决策词（华表关键词黑名单）：HUABIAO 精确匹配 / HUABIAO_LIKE 包含匹配
CREATE TABLE IF NOT EXISTS pb_decision_word (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    word        VARCHAR(64)  NOT NULL,
    type        VARCHAR(32)  NOT NULL COMMENT 'HUABIAO/HUABIAO_LIKE',
    remark      VARCHAR(255),
    deleted     TINYINT      NOT NULL DEFAULT 0,
    created_at  DATETIME,
    updated_at  DATETIME,
    KEY idx_dw_type (type)
);

-- 名单（与原项目一致，黑名单也放在名单表里按 type 区分）
CREATE TABLE IF NOT EXISTS pb_white_list (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    type        VARCHAR(48)  NOT NULL COMMENT 'HUABIAO_USER_ID_BLACKLIST/CPT_SHORT_KEYWORD_WHITE/CPT_NOTIFY_ACCOUNT_IDS',
    item_value  VARCHAR(128) NOT NULL COMMENT '账户 id 或词',
    remark      VARCHAR(255),
    deleted     TINYINT      NOT NULL DEFAULT 0,
    created_at  DATETIME,
    updated_at  DATETIME,
    KEY idx_wl_type_value (type, item_value)
);

-- 华表位已售排期（模拟外部资源系统中品专在华表的买词）
CREATE TABLE IF NOT EXISTS pb_huabiao_occupation (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    word        VARCHAR(64)  NOT NULL COMMENT '小写',
    start_date  DATE         NOT NULL,
    end_date    DATE         NOT NULL,
    source      VARCHAR(32)  NOT NULL DEFAULT '品专',
    created_at  DATETIME,
    updated_at  DATETIME,
    KEY idx_hb_word (word, start_date, end_date)
);

-- 告警记录（对应原项目的告警通知；重建版落库 + 日志，可选 webhook）
CREATE TABLE IF NOT EXISTS pb_alert (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    alert_type  VARCHAR(32)  NOT NULL COMMENT 'DEFAULT/CPT_ORDER/TASK/WEB',
    alert_level VARCHAR(16)  NOT NULL COMMENT 'NORMAL/SERIOUS',
    content     VARCHAR(2000) NOT NULL,
    created_at  DATETIME,
    updated_at  DATETIME,
    KEY idx_alert_time (created_at)
);

-- 邮件发件箱（定时任务发出的通知邮件；重建版不连 SMTP，只记录）
CREATE TABLE IF NOT EXISTS pb_mail_log (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    mail_from   VARCHAR(128) NOT NULL,
    mail_to     VARCHAR(1024) NOT NULL,
    title       VARCHAR(255) NOT NULL,
    content     TEXT         NOT NULL,
    created_at  DATETIME,
    updated_at  DATETIME
);

-- 定时任务执行记录
CREATE TABLE IF NOT EXISTS pb_task_log (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    task_name   VARCHAR(64)  NOT NULL,
    args        VARCHAR(1024),
    status      VARCHAR(16)  NOT NULL COMMENT 'RUNNING/SUCCESS/FAIL',
    message     VARCHAR(2000),
    started_at  DATETIME,
    finished_at DATETIME,
    created_at  DATETIME,
    updated_at  DATETIME,
    KEY idx_task_name (task_name, started_at)
);
