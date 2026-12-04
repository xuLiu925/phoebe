"""收入分析：按天 / 计费方式 / 渠道 / 账户统计收入，并和上一个同长度周期对比（环比）。

收入口径：
  - CPC、CPM：日报 pb_daily_stat.cost（点击扣费、千次展现扣费都会累加到这里），按计划类型拆分。
    计划删除后历史收入照样算（直接 LEFT JOIN pb_plan，不加 deleted = 0）。
  - CPT：按投放天数平摊。询价单售卖的订单用 pb_cpt_sales_order（金额 - 退款），
    按词自助下单的排期用 pb_cpt_order（sales_order_id 为空，总价 - 退款）。
    退款按整单冲减后平摊，没有按退款发生日单独记负数。

用法（连接参数见 phoebe_db.py）：
    python scripts/ops/revenue_report.py                         # 最近 7 天（截至昨天）
    python scripts/ops/revenue_report.py --from 2026-11-01 --to 2026-11-30 --top 20 --xlsx revenue-2026-11.xlsx
"""
import argparse
from collections import defaultdict
from datetime import date, timedelta
from decimal import Decimal, ROUND_HALF_UP

from phoebe_db import connect, print_table, query, write_xlsx

ZERO = Decimal("0")
CENT = Decimal("0.01")


def parse_args():
    p = argparse.ArgumentParser(description="Phoebe 收入分析")
    yesterday = date.today() - timedelta(days=1)
    p.add_argument("--from", dest="start", type=date.fromisoformat, default=yesterday - timedelta(days=6))
    p.add_argument("--to", dest="end", type=date.fromisoformat, default=yesterday)
    p.add_argument("--top", type=int, default=10, help="账户排行取前几名")
    p.add_argument("--xlsx", help="同时导出 Excel（多个工作表）")
    args = p.parse_args()
    if args.start > args.end:
        p.error("--from 不能晚于 --to")
    return args


def days(start, end):
    d = start
    while d <= end:
        yield d
        d += timedelta(days=1)


def bidding(conn, start, end):
    """CPC / CPM：按 日期 × 计划类型 × 渠道 × 账户 聚合。走 uk_stat 的 stat_date 前缀做范围扫描。"""
    return query(conn, """
        SELECT s.stat_date AS d, COALESCE(p.plan_type, '未知计划') AS plan_type, s.channel, s.account_id,
               SUM(s.cost) AS cost, SUM(s.clicks) AS clicks, SUM(s.impressions) AS impressions
          FROM pb_daily_stat s
          LEFT JOIN pb_plan p ON p.id = s.plan_id
         WHERE s.stat_date BETWEEN %s AND %s
         GROUP BY s.stat_date, plan_type, s.channel, s.account_id
    """, (start, end))


def cpt_daily(conn, start, end):
    """CPT：与统计区间有交集的订单，按天平摊后落在区间内的部分。返回 [(日期, 账户, 金额)]。"""
    orders = query(conn, """
        SELECT account_id, effect_date AS s, expire_date AS e, amount - refund_amount AS net
          FROM pb_cpt_sales_order
         WHERE effect_date <= %s AND expire_date >= %s
        UNION ALL
        SELECT account_id, start_date, end_date, total_price - refund_amount
          FROM pb_cpt_order
         WHERE sales_order_id IS NULL AND start_date <= %s AND end_date >= %s
    """, (end, start, end, start))
    out = []
    for o in orders:
        total_days = (o["e"] - o["s"]).days + 1
        if total_days <= 0 or o["net"] <= 0:
            continue
        per_day = Decimal(o["net"]) / total_days
        for d in days(max(o["s"], start), min(o["e"], end)):
            out.append((d, o["account_id"], per_day))
    return out


def collect(conn, start, end):
    by_day = {d: defaultdict(lambda: ZERO) for d in days(start, end)}
    by_channel = defaultdict(lambda: {"cost": ZERO, "clicks": 0, "impressions": 0})
    by_account = defaultdict(lambda: defaultdict(lambda: ZERO))
    for r in bidding(conn, start, end):
        cost = Decimal(r["cost"] or 0)
        by_day[r["d"]][r["plan_type"]] += cost
        ch = by_channel[r["channel"]]
        ch["cost"] += cost
        ch["clicks"] += int(r["clicks"] or 0)
        ch["impressions"] += int(r["impressions"] or 0)
        by_account[r["account_id"]][r["plan_type"]] += cost
    for d, account_id, amount in cpt_daily(conn, start, end):
        by_day[d]["CPT"] += amount
        by_account[account_id]["CPT"] += amount
    return by_day, by_channel, by_account


def money(v):
    return Decimal(v).quantize(CENT, rounding=ROUND_HALF_UP)


def pct(cur, prev):
    if prev == 0:
        return "—" if cur == 0 else "新增"
    return f"{(cur - prev) / prev * 100:+.1f}%"


def main():
    args = parse_args()
    span = (args.end - args.start).days + 1
    prev_end = args.start - timedelta(days=1)
    prev_start = prev_end - timedelta(days=span - 1)

    with connect() as conn:
        by_day, by_channel, by_account = collect(conn, args.start, args.end)
        prev_day, _, _ = collect(conn, prev_start, prev_end)
        names = {r["id"]: r["name"] for r in query(conn, "SELECT id, name FROM pb_account")}

    types = ["CPC", "CPM", "CPT", "未知计划"]
    daily_rows = []
    for d, m in by_day.items():
        row = {"date": d.isoformat(), **{t: money(m[t]) for t in types}}
        row["total"] = money(sum(m.values(), ZERO))
        daily_rows.append(row)
    totals = {t: money(sum((by_day[d][t] for d in by_day), ZERO)) for t in types}
    prev_totals = {t: money(sum((prev_day[d][t] for d in prev_day), ZERO)) for t in types}
    total, prev_total = sum(totals.values(), ZERO), sum(prev_totals.values(), ZERO)
    daily_rows.append({"date": "合计", **totals, "total": total})

    summary_rows = [{"type": t, "cur": totals[t], "prev": prev_totals[t], "chg": pct(totals[t], prev_totals[t])}
                    for t in types if totals[t] or prev_totals[t]]
    summary_rows.append({"type": "合计", "cur": total, "prev": prev_total, "chg": pct(total, prev_total)})

    channel_rows = []
    for ch, v in sorted(by_channel.items(), key=lambda kv: kv[1]["cost"], reverse=True):
        clicks = v["clicks"]
        channel_rows.append({"channel": ch, "cost": money(v["cost"]), "clicks": clicks, "impressions": v["impressions"],
                             "ctr": f"{clicks / v['impressions'] * 100:.2f}%" if v["impressions"] else "—",
                             "cpc": money(v["cost"] / clicks) if clicks else "—"})

    account_rows = []
    for acc, m in by_account.items():
        account_rows.append({"account_id": acc, "name": names.get(acc, f"(账户 #{acc})"),
                             **{t: money(m[t]) for t in types}, "total": money(sum(m.values(), ZERO))})
    account_rows.sort(key=lambda r: r["total"], reverse=True)
    top_rows = account_rows[:args.top]
    for i, r in enumerate(top_rows, start=1):
        r["rank"] = i
        r["share"] = f"{r['total'] / total * 100:.1f}%" if total else "—"

    type_cols = [(t, t) for t in types if totals[t] or any(r[t] for r in daily_rows[:-1])]
    daily_cols = [("date", "日期"), *type_cols, ("total", "合计")]
    summary_cols = [("type", "计费方式"), ("cur", f"本期 {args.start}~{args.end}"),
                    ("prev", f"上期 {prev_start}~{prev_end}"), ("chg", "环比")]
    channel_cols = [("channel", "渠道"), ("cost", "消费"), ("clicks", "点击"), ("impressions", "展现"),
                    ("ctr", "点击率"), ("cpc", "平均点击价格")]
    account_cols = [("rank", "排名"), ("account_id", "账户ID"), ("name", "账户"), *type_cols, ("total", "合计"),
                    ("share", "占比")]

    print(f"Phoebe 收入分析  {args.start} ~ {args.end}（{span} 天）")
    print_table(summary_rows, summary_cols, "汇总与环比")
    print_table(daily_rows, daily_cols, "每日收入")
    print_table(channel_rows, channel_cols, "竞价收入按渠道（CPC + CPM）")
    print_table(top_rows, account_cols, f"账户收入 Top {args.top}")

    if args.xlsx:
        write_xlsx(args.xlsx, [("汇总", summary_rows, summary_cols), ("每日", daily_rows, daily_cols),
                               ("渠道", channel_rows, channel_cols), ("账户", account_rows, account_cols[1:])])
        print(f"\n已导出 {args.xlsx}")


if __name__ == "__main__":
    main()
