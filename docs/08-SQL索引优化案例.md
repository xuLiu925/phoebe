# SQL 索引优化案例：日报表 1095 万行

> 环境：R730（Ubuntu，MySQL 8.0 容器，innodb_buffer_pool_size 2G），2026-12-05 实测。
> 数据是造的（`scripts/perf/02-gen-data.sql`），表结构与项目的 `pb_daily_stat` 完全一致。耗时都是缓存预热后的中位数。
> 原项目大表按 userId % 32 分表（docs/03 B7），具体慢查询和索引设计 [U]；本文是在重建版上复现同类问题，并给出排查方法。

## 1. 背景

`pb_daily_stat` 是问答维度的日报：每天 × 每条问答 × 设备 × 渠道 × 地域一行，每次展现和点击都会做一次 `increment` 累加。数据量随时间线性增长，是全库最大的表。

造的数据：365 天 × 每天 3 万行 = **1095 万行**；2000 个账户，其中账户 1 是大客户，占 5%（54.75 万行）。

## 2. 案例一：模拟检索接口 8.8 秒（竞价路径上的全表扫描）

### 现象

数据量上来以后，模拟检索接口（`POST /api/simulator/search`）从几十毫秒涨到 **8.8 秒**，而这次检索只有 2 个竞价候选。

### 排查

1. **先定位到 SQL**：开 Hibernate SQL 日志（或 MySQL 慢查询日志 `long_query_time=1`），一次检索里两条 SQL 最慢。它们都在竞价的循环里：每个候选问答都会执行一次。

   | 调用位置 | SQL | 作用 |
   |---|---|---|
   | `CandidateLoader.quality` → `StatService.qaHistory` | `WHERE qa_id = ?` | 取问答历史点击率，计算质量度 |
   | `EligibilityService.planBlockers` → `StatService.planCost` | `WHERE plan_id = ? AND stat_date = ?` | 预算检查：计划今天花了多少 |

2. **`EXPLAIN ANALYZE` 看执行计划**：

   ```
   -- qaHistory：qa_id 不是任何索引的最左列 → 全表扫描
   -> Filter: (qa_id = 100)  (actual time=0.156..4059 rows=365)
       -> Table scan on pb_daily_stat  (rows=10.9e+6)                    4059 ms

   -- planCost：只能用 uk_stat 的最左列 stat_date，扫一整天再过滤 plan_id
   -> Filter: (plan_id = 10)  (actual time=0.745..53.4 rows=300)
       -> Index lookup on pb_daily_stat using uk_stat (stat_date='2026-11-30')  (rows=30000)   53 ms
   ```

3. **根因**：表上只有 `uk_stat (stat_date, qa_id, device, channel, region)` 和 `idx_stat_account (account_id, stat_date)`。`qa_id` 虽然在 `uk_stat` 里，但**不是最左列**，最左前缀原则下用不上。每个候选扫一遍全表（4 秒），**耗时随候选数线性增长**：2 个候选实测 8.8 秒；按线性推算，热门词有 7 个候选时约 30 秒（未实测）。

### 修复（`upgrade-2026-12-05-stat-index.sql`）

```sql
ALTER TABLE pb_daily_stat ADD INDEX idx_stat_qa (qa_id), ALGORITHM=INPLACE, LOCK=NONE;
ALTER TABLE pb_daily_stat ADD INDEX idx_stat_plan (plan_id, stat_date), ALGORITHM=INPLACE, LOCK=NONE;
```

- 1095 万行上加两个索引用了 40 秒。MySQL 8 的 Online DDL（`INPLACE` + `LOCK=NONE`）期间不阻塞读写；如果加不了，语句会直接报错，不会悄悄退化成锁表。
- 脚本先查 `information_schema.statistics`，已经有这个索引就跳过，可以重复执行。

### 结果

```
-> Index lookup on pb_daily_stat using idx_stat_qa (qa_id=100)  (rows=365)                         6.7 ms
-> Index lookup on pb_daily_stat using idx_stat_plan (plan_id=10, stat_date='2026-11-30')  (rows=300)   2.0 ms
```

| | 修复前 | 修复后 |
|---|---|---|
| qaHistory 单次 | 4059 ms（扫 1095 万行） | 6.7 ms（扫 365 行） |
| planCost 单次 | 53 ms（扫 3 万行） | 2.0 ms（扫 300 行） |
| **检索接口**（2 个候选，`scripts/perf/api_bench.py`） | **8,776 ms** | **108 ms**（↓98.8%） |

## 3. 案例二：报表查询的索引选择

报表（`ReportService.aggregate`）的 SQL 形态：

```sql
SELECT plan_id, SUM(impressions), SUM(clicks), SUM(cost) FROM pb_daily_stat
WHERE account_id = ? AND stat_date BETWEEN ? AND ? [AND device = ?] [AND channel IN (...)]
GROUP BY plan_id
```

对比三种索引方案（`scripts/perf/bench.py`，账户 1）：

| 查询 | V0 只有 uk_stat | V1 (account_id, stat_date) | V2 覆盖索引 (account_id, stat_date, device, channel, plan_id, 指标列) |
|---|---|---|---|
| Q1 计划报表·近 30 天 | 1,657 ms，range on uk_stat，预估 147 万行 | **156 ms**（↓91%），预估 8.8 万行 | 110 ms，Using index |
| Q2 趋势图·近 30 天 | 1,732 ms | **131 ms** | 77 ms |
| Q3 计划报表·全年·移动·知道流量 | 6,588 ms，**全表扫描** | **1,644 ms** | 780 ms |

**结论：选 V1。** 它就是项目现在 `schema.sql` 里的 `idx_stat_account`。

- V0 → V1 是数量级的提升：从"按日期扫所有账户"变成"只扫这个账户"，区分度高的列放前面。
- V1 → V2 还能再快 30%–50%，因为覆盖索引不用回表。但代价是：
  - 每次展现和点击都会执行 `increment`，更新 impressions、clicks、cost。这三列一旦放进索引，**每次写都要同时改这个二级索引**。日报表写多读少，不值得。
  - 索引大小接近整张表。
- Q3 在 V1 下还要 1.6 秒，是因为全年范围本身有 118 万行。真正的解法不是继续加索引，而是：限制查询范围（例如产品上限制最多查 90 天），或者做按月预汇总表。

## 4. 排查方法（面试可以这样讲）

1. **先确认是哪条 SQL**：慢查询日志、APM、或者在接口里打点。本例的慢不在单条 SQL 有多慢，而在**循环里执行 N 次**。
2. **`EXPLAIN` 看 `type`、`key`、`rows`、`Extra`**：`type=ALL` 是全表扫描；`key` 为空说明没用上索引；`rows` 是预估扫描行数；`Using temporary`/`Using filesort` 说明分组或排序没有走索引。
3. **`EXPLAIN ANALYZE`**（MySQL 8.0.18+）看**实际**耗时和行数，比预估更可靠。
4. **按最左前缀设计联合索引**：等值条件在前，范围条件（日期）在后；区分度高的列在前。
5. **权衡写入成本**：每多一个索引，INSERT/UPDATE 都要多维护一份。写多读少的表要克制。
6. **上线方式**：大表用 Online DDL（或 gh-ost / pt-osc），先在备份库试跑估时间，低峰期执行，脚本可重复执行。

## 5. 复现步骤

```powershell
# 在有 MySQL 的机器上（例如 R730 的 phoebe-mysql 容器），压测库 phoebe_perf 独立于业务库
mysql -uroot -p < scripts/perf/01-init-before.sql
mysql -uroot -p < scripts/perf/02-gen-data.sql          # 约 4–6 分钟
python scripts/perf/bench.py --mysql "docker exec -i -e MYSQL_PWD phoebe-mysql mysql" --port 3306
python scripts/perf/api_bench.py --base http://127.0.0.1:18080 --runs 5   # 接口级，对 docker compose 环境
```
