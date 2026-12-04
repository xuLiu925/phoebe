-- 索引优化压测（第 2 步）：造数据
-- 365 天 × 每天 30000 行 ≈ 1095 万行。2000 个账户；账户 1 是大客户，每天 1500 行（约 5%）。
-- 每天一个事务插入，避免大事务撑爆 undo。耗时与磁盘有关，本机 SSD 约几分钟。
USE phoebe_perf;

DROP PROCEDURE IF EXISTS gen_daily_stat;
DELIMITER //
CREATE PROCEDURE gen_daily_stat(IN days INT, IN rows_per_day INT)
BEGIN
    DECLARE d INT DEFAULT 0;
    WHILE d < days DO
        START TRANSACTION;
        INSERT INTO pb_daily_stat (stat_date, account_id, plan_id, unit_id, qa_id, device, channel, region,
                                   impressions, clicks, cost)
        SELECT DATE_SUB('2026-11-30', INTERVAL d DAY),
               acc,
               acc * 10 + n % 5,
               (acc * 10 + n % 5) * 10 + n % 7,
               n,
               IF(n % 3 = 0, 'PC', 'MOBILE'),
               ELT(1 + n % 4, 'SEARCH', 'ZHIDAO', 'BAOBAO', 'BAOBAO_APP'),
               ELT(1 + n % 6, '北京', '上海', '广东', '浙江', '河南', '四川'),
               100 + (n * 7 + d) % 900,
               (n + d) % 40,
               ROUND(((n + d) % 40) * (0.3 + (n % 10) / 10), 2)
        FROM (SELECT n, IF(n < 1500, 1, 2 + n % 1999) AS acc FROM seq WHERE n < rows_per_day) s;
        COMMIT;
        SET d = d + 1;
    END WHILE;
END //
DELIMITER ;

CALL gen_daily_stat(365, 30000);
ANALYZE TABLE pb_daily_stat;
SELECT COUNT(*) AS total_rows, SUM(account_id = 1) AS account1_rows FROM pb_daily_stat;
