-- =====================================================================
-- 已有 MySQL 库升级（2026-11-29）：持久层改为 Spring Data JPA / Hibernate 6。
-- 业务表（实体继承 BaseEntity 的表）增加乐观锁版本 version、创建人 creator、最后修改人 updater。
-- 新库无需执行（schema.sql 已包含）。可重复执行：列已存在则跳过。
-- 需先执行 upgrade-2026-11-28.sql（其中新建的表也在本脚本范围内）。
-- 用法：mysql -u<user> -p <库名> < upgrade-2026-11-29-jpa.sql
-- =====================================================================

-- pb_account
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_account' AND column_name = 'version') = 0,
    'ALTER TABLE pb_account ADD COLUMN version INT NOT NULL DEFAULT 0 COMMENT ''乐观锁版本（JPA @Version），每次更新 +1''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_account' AND column_name = 'creator') = 0,
    'ALTER TABLE pb_account ADD COLUMN creator VARCHAR(64) COMMENT ''创建人（登录用户名，后台任务为 system）''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_account' AND column_name = 'updater') = 0,
    'ALTER TABLE pb_account ADD COLUMN updater VARCHAR(64) COMMENT ''最后修改人''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- pb_user
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_user' AND column_name = 'version') = 0,
    'ALTER TABLE pb_user ADD COLUMN version INT NOT NULL DEFAULT 0 COMMENT ''乐观锁版本（JPA @Version），每次更新 +1''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_user' AND column_name = 'creator') = 0,
    'ALTER TABLE pb_user ADD COLUMN creator VARCHAR(64) COMMENT ''创建人（登录用户名，后台任务为 system）''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_user' AND column_name = 'updater') = 0,
    'ALTER TABLE pb_user ADD COLUMN updater VARCHAR(64) COMMENT ''最后修改人''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- pb_plan
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_plan' AND column_name = 'version') = 0,
    'ALTER TABLE pb_plan ADD COLUMN version INT NOT NULL DEFAULT 0 COMMENT ''乐观锁版本（JPA @Version），每次更新 +1''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_plan' AND column_name = 'creator') = 0,
    'ALTER TABLE pb_plan ADD COLUMN creator VARCHAR(64) COMMENT ''创建人（登录用户名，后台任务为 system）''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_plan' AND column_name = 'updater') = 0,
    'ALTER TABLE pb_plan ADD COLUMN updater VARCHAR(64) COMMENT ''最后修改人''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- pb_unit
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_unit' AND column_name = 'version') = 0,
    'ALTER TABLE pb_unit ADD COLUMN version INT NOT NULL DEFAULT 0 COMMENT ''乐观锁版本（JPA @Version），每次更新 +1''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_unit' AND column_name = 'creator') = 0,
    'ALTER TABLE pb_unit ADD COLUMN creator VARCHAR(64) COMMENT ''创建人（登录用户名，后台任务为 system）''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_unit' AND column_name = 'updater') = 0,
    'ALTER TABLE pb_unit ADD COLUMN updater VARCHAR(64) COMMENT ''最后修改人''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- pb_question_answer
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_question_answer' AND column_name = 'version') = 0,
    'ALTER TABLE pb_question_answer ADD COLUMN version INT NOT NULL DEFAULT 0 COMMENT ''乐观锁版本（JPA @Version），每次更新 +1''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_question_answer' AND column_name = 'creator') = 0,
    'ALTER TABLE pb_question_answer ADD COLUMN creator VARCHAR(64) COMMENT ''创建人（登录用户名，后台任务为 system）''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_question_answer' AND column_name = 'updater') = 0,
    'ALTER TABLE pb_question_answer ADD COLUMN updater VARCHAR(64) COMMENT ''最后修改人''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- pb_creative
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_creative' AND column_name = 'version') = 0,
    'ALTER TABLE pb_creative ADD COLUMN version INT NOT NULL DEFAULT 0 COMMENT ''乐观锁版本（JPA @Version），每次更新 +1''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_creative' AND column_name = 'creator') = 0,
    'ALTER TABLE pb_creative ADD COLUMN creator VARCHAR(64) COMMENT ''创建人（登录用户名，后台任务为 system）''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_creative' AND column_name = 'updater') = 0,
    'ALTER TABLE pb_creative ADD COLUMN updater VARCHAR(64) COMMENT ''最后修改人''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- pb_middle_page
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_middle_page' AND column_name = 'version') = 0,
    'ALTER TABLE pb_middle_page ADD COLUMN version INT NOT NULL DEFAULT 0 COMMENT ''乐观锁版本（JPA @Version），每次更新 +1''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_middle_page' AND column_name = 'creator') = 0,
    'ALTER TABLE pb_middle_page ADD COLUMN creator VARCHAR(64) COMMENT ''创建人（登录用户名，后台任务为 system）''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_middle_page' AND column_name = 'updater') = 0,
    'ALTER TABLE pb_middle_page ADD COLUMN updater VARCHAR(64) COMMENT ''最后修改人''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- pb_middle_page_version
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_middle_page_version' AND column_name = 'version') = 0,
    'ALTER TABLE pb_middle_page_version ADD COLUMN version INT NOT NULL DEFAULT 0 COMMENT ''乐观锁版本（JPA @Version），每次更新 +1''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_middle_page_version' AND column_name = 'creator') = 0,
    'ALTER TABLE pb_middle_page_version ADD COLUMN creator VARCHAR(64) COMMENT ''创建人（登录用户名，后台任务为 system）''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_middle_page_version' AND column_name = 'updater') = 0,
    'ALTER TABLE pb_middle_page_version ADD COLUMN updater VARCHAR(64) COMMENT ''最后修改人''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- pb_enterprise_knowledge
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_enterprise_knowledge' AND column_name = 'version') = 0,
    'ALTER TABLE pb_enterprise_knowledge ADD COLUMN version INT NOT NULL DEFAULT 0 COMMENT ''乐观锁版本（JPA @Version），每次更新 +1''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_enterprise_knowledge' AND column_name = 'creator') = 0,
    'ALTER TABLE pb_enterprise_knowledge ADD COLUMN creator VARCHAR(64) COMMENT ''创建人（登录用户名，后台任务为 system）''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_enterprise_knowledge' AND column_name = 'updater') = 0,
    'ALTER TABLE pb_enterprise_knowledge ADD COLUMN updater VARCHAR(64) COMMENT ''最后修改人''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- pb_image_asset
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_image_asset' AND column_name = 'version') = 0,
    'ALTER TABLE pb_image_asset ADD COLUMN version INT NOT NULL DEFAULT 0 COMMENT ''乐观锁版本（JPA @Version），每次更新 +1''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_image_asset' AND column_name = 'creator') = 0,
    'ALTER TABLE pb_image_asset ADD COLUMN creator VARCHAR(64) COMMENT ''创建人（登录用户名，后台任务为 system）''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_image_asset' AND column_name = 'updater') = 0,
    'ALTER TABLE pb_image_asset ADD COLUMN updater VARCHAR(64) COMMENT ''最后修改人''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- pb_audit_task
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_audit_task' AND column_name = 'version') = 0,
    'ALTER TABLE pb_audit_task ADD COLUMN version INT NOT NULL DEFAULT 0 COMMENT ''乐观锁版本（JPA @Version），每次更新 +1''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_audit_task' AND column_name = 'creator') = 0,
    'ALTER TABLE pb_audit_task ADD COLUMN creator VARCHAR(64) COMMENT ''创建人（登录用户名，后台任务为 system）''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_audit_task' AND column_name = 'updater') = 0,
    'ALTER TABLE pb_audit_task ADD COLUMN updater VARCHAR(64) COMMENT ''最后修改人''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- pb_cpt_order
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_cpt_order' AND column_name = 'version') = 0,
    'ALTER TABLE pb_cpt_order ADD COLUMN version INT NOT NULL DEFAULT 0 COMMENT ''乐观锁版本（JPA @Version），每次更新 +1''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_cpt_order' AND column_name = 'creator') = 0,
    'ALTER TABLE pb_cpt_order ADD COLUMN creator VARCHAR(64) COMMENT ''创建人（登录用户名，后台任务为 system）''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_cpt_order' AND column_name = 'updater') = 0,
    'ALTER TABLE pb_cpt_order ADD COLUMN updater VARCHAR(64) COMMENT ''最后修改人''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- pb_decision_word
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_decision_word' AND column_name = 'version') = 0,
    'ALTER TABLE pb_decision_word ADD COLUMN version INT NOT NULL DEFAULT 0 COMMENT ''乐观锁版本（JPA @Version），每次更新 +1''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_decision_word' AND column_name = 'creator') = 0,
    'ALTER TABLE pb_decision_word ADD COLUMN creator VARCHAR(64) COMMENT ''创建人（登录用户名，后台任务为 system）''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_decision_word' AND column_name = 'updater') = 0,
    'ALTER TABLE pb_decision_word ADD COLUMN updater VARCHAR(64) COMMENT ''最后修改人''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- pb_white_list
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_white_list' AND column_name = 'version') = 0,
    'ALTER TABLE pb_white_list ADD COLUMN version INT NOT NULL DEFAULT 0 COMMENT ''乐观锁版本（JPA @Version），每次更新 +1''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_white_list' AND column_name = 'creator') = 0,
    'ALTER TABLE pb_white_list ADD COLUMN creator VARCHAR(64) COMMENT ''创建人（登录用户名，后台任务为 system）''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_white_list' AND column_name = 'updater') = 0,
    'ALTER TABLE pb_white_list ADD COLUMN updater VARCHAR(64) COMMENT ''最后修改人''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- pb_huabiao_occupation
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_huabiao_occupation' AND column_name = 'version') = 0,
    'ALTER TABLE pb_huabiao_occupation ADD COLUMN version INT NOT NULL DEFAULT 0 COMMENT ''乐观锁版本（JPA @Version），每次更新 +1''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_huabiao_occupation' AND column_name = 'creator') = 0,
    'ALTER TABLE pb_huabiao_occupation ADD COLUMN creator VARCHAR(64) COMMENT ''创建人（登录用户名，后台任务为 system）''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_huabiao_occupation' AND column_name = 'updater') = 0,
    'ALTER TABLE pb_huabiao_occupation ADD COLUMN updater VARCHAR(64) COMMENT ''最后修改人''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- pb_alert
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_alert' AND column_name = 'version') = 0,
    'ALTER TABLE pb_alert ADD COLUMN version INT NOT NULL DEFAULT 0 COMMENT ''乐观锁版本（JPA @Version），每次更新 +1''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_alert' AND column_name = 'creator') = 0,
    'ALTER TABLE pb_alert ADD COLUMN creator VARCHAR(64) COMMENT ''创建人（登录用户名，后台任务为 system）''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_alert' AND column_name = 'updater') = 0,
    'ALTER TABLE pb_alert ADD COLUMN updater VARCHAR(64) COMMENT ''最后修改人''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- pb_mail_log
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_mail_log' AND column_name = 'version') = 0,
    'ALTER TABLE pb_mail_log ADD COLUMN version INT NOT NULL DEFAULT 0 COMMENT ''乐观锁版本（JPA @Version），每次更新 +1''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_mail_log' AND column_name = 'creator') = 0,
    'ALTER TABLE pb_mail_log ADD COLUMN creator VARCHAR(64) COMMENT ''创建人（登录用户名，后台任务为 system）''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_mail_log' AND column_name = 'updater') = 0,
    'ALTER TABLE pb_mail_log ADD COLUMN updater VARCHAR(64) COMMENT ''最后修改人''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- pb_task_log
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_task_log' AND column_name = 'version') = 0,
    'ALTER TABLE pb_task_log ADD COLUMN version INT NOT NULL DEFAULT 0 COMMENT ''乐观锁版本（JPA @Version），每次更新 +1''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_task_log' AND column_name = 'creator') = 0,
    'ALTER TABLE pb_task_log ADD COLUMN creator VARCHAR(64) COMMENT ''创建人（登录用户名，后台任务为 system）''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'pb_task_log' AND column_name = 'updater') = 0,
    'ALTER TABLE pb_task_log ADD COLUMN updater VARCHAR(64) COMMENT ''最后修改人''', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
