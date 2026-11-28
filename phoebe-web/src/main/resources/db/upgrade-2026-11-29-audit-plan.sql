-- =====================================================================
-- 已有 MySQL 库升级（2026-11-29）：审核结果表、审核渠道、计划类型、计划前链字段、问答 qid、埋点表。
-- 新库无需执行（schema.sql 已包含）。可重复执行。
-- 用法：mysql -u<user> -p <库名> < upgrade-2026-11-29-audit-plan.sql
-- =====================================================================

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_audit_task' AND column_name = 'audit_mode') = 0,
    'ALTER TABLE pb_audit_task ADD COLUMN audit_mode VARCHAR(16) NOT NULL DEFAULT ''INCREMENT''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_plan' AND column_name = 'plan_type') = 0,
    'ALTER TABLE pb_plan ADD COLUMN plan_type VARCHAR(8) NOT NULL DEFAULT ''CPC''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_plan' AND column_name = 'front_status') = 0,
    'ALTER TABLE pb_plan ADD COLUMN front_status VARCHAR(16) NULL', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_plan' AND column_name = 'front_reasons') = 0,
    'ALTER TABLE pb_plan ADD COLUMN front_reasons VARCHAR(512) NULL', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_plan' AND column_name = 'front_refresh_time') = 0,
    'ALTER TABLE pb_plan ADD COLUMN front_refresh_time DATETIME NULL', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- =====================================================================
-- 2026-11-29：审核结果回写、计划类型、计划前链
-- =====================================================================

-- 审核结果（模拟外部审核系统产出）：auditNotifyTask 按物料取最新一条回写，成功后 completed=1
CREATE TABLE IF NOT EXISTS pb_audit_result (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    audit_task_id   BIGINT       NOT NULL,
    account_id      BIGINT       NOT NULL,
    material_type   VARCHAR(16)  NOT NULL COMMENT 'QA/MIDDLE_PAGE/CREATIVE',
    material_id     BIGINT       NOT NULL COMMENT 'QA/创意 id；中间页为版本 id',
    status          VARCHAR(16)  NOT NULL COMMENT 'APPROVED/REJECTED',
    audit_mode      VARCHAR(16)  NOT NULL DEFAULT 'INCREMENT' COMMENT 'INCREMENT/PATROL',
    manual_reasons  VARCHAR(1024) COMMENT '人审理由 JSON 数组（回写时优先）',
    machine_reasons VARCHAR(1024) COMMENT '机审理由 JSON 数组',
    auditor_id      BIGINT,
    completed       TINYINT      NOT NULL DEFAULT 0 COMMENT '0 未回写 / 1 已回写',
    completed_at    DATETIME,
    created_at      DATETIME,
    updated_at      DATETIME,
    version         INT          NOT NULL DEFAULT 0,
    creator         VARCHAR(64),
    updater         VARCHAR(64),
    KEY idx_ar_completed (completed, audit_mode),
    KEY idx_ar_material (material_type, material_id)
);

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_question_answer' AND column_name = 'qid') = 0,
    'ALTER TABLE pb_question_answer ADD COLUMN qid BIGINT NULL', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_question_answer' AND column_name = 'encrypt_qid') = 0,
    'ALTER TABLE pb_question_answer ADD COLUMN encrypt_qid VARCHAR(64) NULL', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 埋点事件（原项目发往统一埋点平台，重建版落库）
CREATE TABLE IF NOT EXISTS pb_event_track (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    product_line  VARCHAR(16)  NOT NULL DEFAULT 'ZSYX',
    event_type    VARCHAR(32)  NOT NULL COMMENT 'ZSYX_IDEA/ZSYX_CPT',
    event_stage   VARCHAR(32)  NOT NULL COMMENT 'PREPROCESS/LOCK_DATE_RANGES',
    ader_id       BIGINT,
    biz_id        BIGINT       NOT NULL DEFAULT 0,
    detail        VARCHAR(2000),
    created_at    DATETIME,
    updated_at    DATETIME,
    version       INT          NOT NULL DEFAULT 0,
    creator       VARCHAR(64),
    updater       VARCHAR(64),
    KEY idx_et_type (event_type, event_stage)
);
