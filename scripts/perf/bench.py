"""索引优化压测（第 3 步）：对比不同索引方案下报表查询的执行计划与耗时。

前提：已执行 01-init-before.sql、02-gen-data.sql（压测库 phoebe_perf）。
用法（密码走环境变量，不写在命令行里）：
    $env:MYSQL_PWD = "..."            # 无密码的本地压测实例可不设
    python scripts/perf/bench.py --mysql D:/java/mysql-8.3.0-winx64/bin/mysql --port 3307
    # MySQL 跑在容器里时，--mysql 可以是一条命令前缀：
    python3 scripts/perf/bench.py --mysql "docker exec -i -e MYSQL_PWD phoebe-mysql mysql" --port 3306

每个方案：建索引 → ANALYZE → 每条查询先预热一次，再跑 N 次 EXPLAIN ANALYZE，取实际耗时中位数。
结果以 Markdown 表格输出，可直接贴进 docs/08-SQL索引优化案例.md。
"""
import argparse
import re
import shlex
import statistics
import subprocess

# 报表查询：与 ReportService.aggregate() 经 Hibernate 生成的 SQL 形态一致（WHERE 账户 + 日期区间 [+ 设备/渠道] GROUP BY 维度）
QUERIES = {
    "Q1 计划报表·近30天": """
        SELECT plan_id, SUM(impressions), SUM(clicks), SUM(cost) FROM pb_daily_stat
        WHERE account_id = 1 AND stat_date BETWEEN '2026-11-01' AND '2026-11-30'
        GROUP BY plan_id""",
    "Q2 趋势图·近30天": """
        SELECT stat_date, SUM(impressions), SUM(clicks), SUM(cost) FROM pb_daily_stat
        WHERE account_id = 1 AND stat_date BETWEEN '2026-11-01' AND '2026-11-30'
        GROUP BY stat_date ORDER BY stat_date""",
    "Q3 计划报表·全年·移动·知道流量": """
        SELECT plan_id, SUM(impressions), SUM(clicks), SUM(cost) FROM pb_daily_stat
        WHERE channel IN ('SEARCH', 'ZHIDAO') AND account_id = 1
          AND stat_date BETWEEN '2025-12-01' AND '2026-11-30' AND device = 'MOBILE'
        GROUP BY plan_id""",
}

# 索引方案：每个方案先删掉其它方案的索引，只保留 uk_stat + 本方案
EXTRA_INDEXES = {
    "idx_stat_account": "(account_id, stat_date)",
    "idx_stat_cover": "(account_id, stat_date, device, channel, plan_id, impressions, clicks, cost)",
}
VARIANTS = [
    ("V0 优化前：仅 uk_stat(stat_date, qa_id, …)", []),
    ("V1 联合索引 (account_id, stat_date)", ["idx_stat_account"]),
    ("V2 覆盖索引 (account_id, stat_date, device, channel, plan_id, 指标列)", ["idx_stat_cover"]),
]


def mysql(args, sql):
    cmd = shlex.split(args.mysql) + ["-u", args.user, "-h", args.host, "-P", str(args.port), "--default-character-set=utf8mb4",
           "-N", "-B", "-r", args.db, "-e", sql]
    out = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8")
    if out.returncode != 0:
        raise RuntimeError(out.stderr)
    return out.stdout


def existing_indexes(args):
    out = mysql(args, "SELECT DISTINCT index_name FROM information_schema.statistics "
                      "WHERE table_schema = DATABASE() AND table_name = 'pb_daily_stat'")
    return set(out.split())


def apply_variant(args, wanted):
    have = existing_indexes(args)
    for name, cols in EXTRA_INDEXES.items():
        if name in have and name not in wanted:
            mysql(args, f"ALTER TABLE pb_daily_stat DROP INDEX {name}")
        if name in wanted and name not in have:
            mysql(args, f"ALTER TABLE pb_daily_stat ADD INDEX {name} {cols}")
    mysql(args, "ANALYZE TABLE pb_daily_stat")


def explain(args, sql):
    """传统 EXPLAIN：type / key / rows / Extra。"""
    out = mysql(args, "EXPLAIN " + sql)
    cols = out.strip().split("\t")
    # id select_type table partitions type possible_keys key key_len ref rows filtered Extra
    return {"type": cols[4], "key": cols[6], "rows": cols[9], "extra": cols[11]}


def analyze_ms(args, sql):
    out = mysql(args, "EXPLAIN ANALYZE " + sql)
    m = re.search(r"actual time=[\d.]+\.\.([\d.]+)", out)
    return float(m.group(1)) if m else float("nan")


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--mysql", default="mysql")
    p.add_argument("--host", default="127.0.0.1")
    p.add_argument("--port", type=int, default=3306)
    p.add_argument("--user", default="root")
    p.add_argument("--db", default="phoebe_perf")
    p.add_argument("--runs", type=int, default=5)
    args = p.parse_args()

    print("| 方案 | 查询 | type | key | 预估扫描行 | Extra | 耗时中位数 |")
    print("|---|---|---|---|---|---|---|")
    for vname, idx in VARIANTS:
        apply_variant(args, idx)
        for qname, sql in QUERIES.items():
            sql = " ".join(sql.split())
            e = explain(args, sql)
            analyze_ms(args, sql)  # 预热
            ms = statistics.median(analyze_ms(args, sql) for _ in range(args.runs))
            print(f"| {vname} | {qname} | {e['type']} | {e['key']} | {e['rows']} | {e['extra']} | {ms:,.0f} ms |", flush=True)


if __name__ == "__main__":
    main()
