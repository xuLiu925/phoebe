-- =====================================================================
-- 已有 MySQL 库升级（2026-12-01）：CPM 计费累计表、CPT 限时优惠。新库无需执行。可重复执行。
-- =====================================================================

-- CPM 计费累计：展现计费不足 0.01 元的部分先累计，满一分再扣（重建实现 [I]）
CREATE TABLE IF NOT EXISTS pb_cpm_accrual (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    account_id       BIGINT         NOT NULL,
    plan_id          BIGINT         NOT NULL,
    qa_id            BIGINT         NOT NULL,
    impressions      BIGINT         NOT NULL DEFAULT 0 COMMENT '累计计费展现数',
    pending_amount   DECIMAL(14, 6) NOT NULL DEFAULT 0 COMMENT '未结算金额（不足 0.01 元）',
    settled_amount   DECIMAL(14, 2) NOT NULL DEFAULT 0 COMMENT '已扣费金额',
    created_at       DATETIME,
    updated_at       DATETIME,
    version          INT          NOT NULL DEFAULT 0,
    creator          VARCHAR(64),
    updater          VARCHAR(64),
    UNIQUE KEY uk_cpm_qa (qa_id)
);

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_cpt_ask_order' AND column_name = 'original_unit_price') = 0,
    'ALTER TABLE pb_cpt_ask_order ADD COLUMN original_unit_price DECIMAL(12, 2) NULL', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_cpt_ask_order' AND column_name = 'promotion_id') = 0,
    'ALTER TABLE pb_cpt_ask_order ADD COLUMN promotion_id BIGINT NULL', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_cpt_ask_order' AND column_name = 'promotion_title') = 0,
    'ALTER TABLE pb_cpt_ask_order ADD COLUMN promotion_title VARCHAR(128) NULL', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- CPT 限时优惠（对应原项目 table_cpt_promotion）
CREATE TABLE IF NOT EXISTS pb_cpt_promotion (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    package_code  VARCHAR(32)   NOT NULL COMMENT '套餐编码（原项目子资源 id）',
    title         VARCHAR(128)  NOT NULL DEFAULT '' COMMENT '优惠提示信息',
    discount      VARCHAR(512)  NOT NULL DEFAULT '' COMMENT '优惠具体配置 JSON',
    effect_time   DATETIME      NOT NULL COMMENT '生效时间',
    expire_time   DATETIME      NOT NULL COMMENT '失效时间',
    status        TINYINT(1)    NOT NULL DEFAULT 1 COMMENT '是否生效',
    hidden        TINYINT(1)    NOT NULL DEFAULT 0 COMMENT '隐藏（不对外披露）',
    promo_order   INT           NOT NULL DEFAULT 0 COMMENT '优惠优先级（原项目字段 order）',
    created_at    DATETIME,
    updated_at    DATETIME,
    version       INT          NOT NULL DEFAULT 0,
    creator       VARCHAR(64),
    updater       VARCHAR(64),
    KEY idx_promo_package (package_code)
);
