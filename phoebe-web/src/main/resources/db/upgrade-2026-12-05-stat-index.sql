-- 2026-12-05 日报表补索引（可重复执行；大表加索引前先在备份库试跑，MySQL 8 为 Online DDL，不锁读写）
-- 背景：竞价时每个候选问答都要查 qaHistory（WHERE qa_id = ?）和 planCost（WHERE plan_id = ? AND stat_date = ?），
-- 两个条件都不是任何索引的最左列：前者全表扫描，后者按日期扫一整天。1095 万行时一次模拟检索 30 秒以上，详见 docs/08-SQL索引优化案例.md。

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.statistics
               WHERE table_schema = DATABASE() AND table_name = 'pb_daily_stat' AND index_name = 'idx_stat_qa') = 0,
    'ALTER TABLE pb_daily_stat ADD INDEX idx_stat_qa (qa_id), ALGORITHM=INPLACE, LOCK=NONE', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.statistics
               WHERE table_schema = DATABASE() AND table_name = 'pb_daily_stat' AND index_name = 'idx_stat_plan') = 0,
    'ALTER TABLE pb_daily_stat ADD INDEX idx_stat_plan (plan_id, stat_date), ALGORITHM=INPLACE, LOCK=NONE', 'DO 0');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
