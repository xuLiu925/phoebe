-- 索引优化压测（第 1 步）：建独立压测库，表结构 = 优化前
-- 用法：mysql -uroot -p < scripts/perf/01-init-before.sql
-- 注意：只在单独的压测库 phoebe_perf 里执行，不要连业务库。
DROP DATABASE IF EXISTS phoebe_perf;
CREATE DATABASE phoebe_perf DEFAULT CHARSET utf8mb4 COLLATE utf8mb4_general_ci;
USE phoebe_perf;

-- 与 db/schema.sql 中的 pb_daily_stat 字段完全一致；
-- 区别：只保留日报去重用的唯一键 uk_stat（stat_date 打头），没有按账户查询的索引 —— 这就是"优化前"。
CREATE TABLE pb_daily_stat (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    stat_date    DATE           NOT NULL,
    account_id   BIGINT         NOT NULL,
    plan_id      BIGINT         NOT NULL,
    unit_id      BIGINT         NOT NULL,
    qa_id        BIGINT         NOT NULL,
    device       VARCHAR(16)    NOT NULL,
    channel      VARCHAR(16)    NOT NULL DEFAULT 'ZHIDAO',
    region       VARCHAR(32)    NOT NULL DEFAULT '未知',
    impressions  BIGINT         NOT NULL DEFAULT 0,
    clicks       BIGINT         NOT NULL DEFAULT 0,
    cost         DECIMAL(14, 2) NOT NULL DEFAULT 0,
    UNIQUE KEY uk_stat (stat_date, qa_id, device, channel, region)
);

-- 数字辅助表 0..29999
CREATE TABLE seq (n INT PRIMARY KEY);
SET SESSION cte_max_recursion_depth = 100000;
INSERT INTO seq (n)
WITH RECURSIVE t(n) AS (SELECT 0 UNION ALL SELECT n + 1 FROM t WHERE n < 29999)
SELECT n FROM t;
