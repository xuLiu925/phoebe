-- =====================================================================
-- 已有 MySQL 库升级（2026-11-30）：CPT 售卖流程（询价单、订单、计划绑定订单、排期补量）。
-- 新库无需执行（schema.sql 已包含）。可重复执行。
-- 用法：mysql -u<user> -p <库名> < upgrade-2026-11-30-cpt-sales.sql
-- =====================================================================

-- 排期的包断词改为最长 128（询价单售卖流程锁定的是问题标题，最长 98 个字符）
ALTER TABLE pb_cpt_order MODIFY COLUMN keyword VARCHAR(128) NOT NULL;
ALTER TABLE pb_cpt_order MODIFY COLUMN keyword_norm VARCHAR(128) NOT NULL;

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_plan' AND column_name = 'cpt_ask_order_id') = 0,
    'ALTER TABLE pb_plan ADD COLUMN cpt_ask_order_id BIGINT NULL', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_plan' AND column_name = 'cpt_order_id') = 0,
    'ALTER TABLE pb_plan ADD COLUMN cpt_order_id BIGINT NULL', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_plan' AND column_name = 'online_date') = 0,
    'ALTER TABLE pb_plan ADD COLUMN online_date DATE NULL', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_plan' AND column_name = 'offline_date') = 0,
    'ALTER TABLE pb_plan ADD COLUMN offline_date DATE NULL', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_cpt_order' AND column_name = 'sales_order_id') = 0,
    'ALTER TABLE pb_cpt_order ADD COLUMN sales_order_id BIGINT NULL', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_cpt_order' AND column_name = 'supplement') = 0,
    'ALTER TABLE pb_cpt_order ADD COLUMN supplement TINYINT(1) NOT NULL DEFAULT 0', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- CPT 询价单（销售录入，广告主确认后生成订单；对应原项目 AskOrder）
CREATE TABLE IF NOT EXISTS pb_cpt_ask_order (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    account_id       BIGINT         NOT NULL,
    package_code     VARCHAR(32)    NOT NULL COMMENT '套餐编码（原项目子资源）',
    package_name     VARCHAR(64)    NOT NULL,
    period_days      INT            NOT NULL COMMENT '投放周期天数',
    copies           INT            NOT NULL DEFAULT 1 COMMENT '份数',
    idea_limit_size  INT            NOT NULL COMMENT '每份可建问题数',
    effect_date      DATE           NOT NULL,
    expire_date      DATE           NOT NULL,
    unit_price       DECIMAL(12, 2) NOT NULL COMMENT '每份价格',
    total_price      DECIMAL(12, 2) NOT NULL,
    sales_email      VARCHAR(128)   COMMENT '销售邮箱（华表冲突巡检邮件抄送）',
    remark           VARCHAR(255),
    status           VARCHAR(16)    NOT NULL DEFAULT 'ASKING' COMMENT 'ASKING/ORDERED/CANCELED/REFUND',
    created_at       DATETIME,
    updated_at       DATETIME,
    version          INT          NOT NULL DEFAULT 0,
    creator          VARCHAR(64),
    updater          VARCHAR(64),
    KEY idx_ask_account (account_id)
);

-- CPT 订单（询价单确认后生成；对应原项目 CptOrder，决定 CPT 计划上下线日期与问题数上限）
CREATE TABLE IF NOT EXISTS pb_cpt_sales_order (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    account_id       BIGINT         NOT NULL,
    ask_order_id     BIGINT         NOT NULL,
    effect_date      DATE           NOT NULL,
    expire_date      DATE           NOT NULL,
    copies           INT            NOT NULL DEFAULT 1,
    idea_limit       INT            NOT NULL COMMENT '可建问题数 = 每份问题数 × 份数',
    amount           DECIMAL(12, 2) NOT NULL,
    refund_amount    DECIMAL(12, 2) NOT NULL DEFAULT 0,
    status           VARCHAR(16)    NOT NULL DEFAULT 'WAIT_ONLINE' COMMENT 'WAIT_ONLINE/ONLINE/OFFLINE',
    offline_at       DATETIME,
    created_at       DATETIME,
    updated_at       DATETIME,
    version          INT          NOT NULL DEFAULT 0,
    creator          VARCHAR(64),
    updater          VARCHAR(64),
    KEY idx_so_account (account_id),
    KEY idx_so_ask (ask_order_id)
);
