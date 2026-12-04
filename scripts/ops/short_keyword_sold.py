"""一键查询短词售出情况（给产品、运营用）。

短词：CPT 词按 GBK 字节数计算长度，默认 ≤ 4 字节（两个汉字以内，如"眼霜"）。
项目规则是低于 4 字节（phoebe.rules.cpt-keyword-min-bytes）的词必须在短词白名单 CPT_SHORT_KEYWORD_WHITE 里才能卖，
所以结果里会标出"低于售卖下限"和"在白名单"两列，方便核对有没有不该卖出的短词。

两种用法：
  1. 列出某段时间内所有在投 / 已售的短词：
       python scripts/ops/short_keyword_sold.py --from 2026-12-01 --to 2026-12-31
  2. 查指定的几个词在这段时间有没有被卖、被谁买走（不限长度）：
       python scripts/ops/short_keyword_sold.py --keywords 眼霜,面霜,SK --from 2026-12-01 --to 2026-12-31
  加 --csv out.csv 导出。

数据来源：CPT 排期表 pb_cpt_order（询价单售卖和按词自助下单两种排期都在这里），只读。
"""
import argparse
import re
from datetime import date, timedelta

from phoebe_db import connect, print_table, query, write_csv

# 与 TextRules.normalizeKeyword 一致：去掉标点、符号、空白，转小写
_NORM = re.compile(r"[\s\W_]+", re.UNICODE)


def normalize(word):
    return _NORM.sub("", word).lower()


def parse_args():
    p = argparse.ArgumentParser(description="短词售出查询")
    today = date.today()
    p.add_argument("--from", dest="start", type=date.fromisoformat, default=today)
    p.add_argument("--to", dest="end", type=date.fromisoformat, default=today + timedelta(days=30))
    p.add_argument("--max-bytes", type=int, default=4, help="短词上限（GBK 字节数，含），默认 4 = 两个汉字")
    p.add_argument("--min-sale-bytes", type=int, default=4, help="售卖下限（与 phoebe.rules.cpt-keyword-min-bytes 一致）")
    p.add_argument("--keywords", help="逗号分隔；指定后只查这些词，不限长度")
    p.add_argument("--include-canceled", action="store_true", help="包含已取消的排期")
    p.add_argument("--csv", help="导出 CSV")
    args = p.parse_args()
    if args.start > args.end:
        p.error("--from 不能晚于 --to")
    return args


def status_of(row, today):
    if row["status"] == "CANCELED":
        return "已取消"
    if row["start_date"] > today:
        return "待开始"
    if row["end_date"] < today:
        return "已结束"
    return "投放中"


def main():
    args = parse_args()
    params = [args.end, args.start]
    sql = """
        SELECT o.id, o.keyword, o.keyword_norm, LENGTH(CONVERT(o.keyword_norm USING gbk)) AS gbk_bytes,
               o.account_id, a.name AS account_name, o.plan_id, o.qa_id, o.start_date, o.end_date, o.status,
               o.sales_order_id, o.supplement, o.total_price,
               EXISTS (SELECT 1 FROM pb_white_list w
                        WHERE w.type = 'CPT_SHORT_KEYWORD_WHITE' AND w.deleted = 0
                          AND w.item_value IN (o.keyword, o.keyword_norm)) AS whitelisted
          FROM pb_cpt_order o
          LEFT JOIN pb_account a ON a.id = o.account_id
         WHERE o.start_date <= %s AND o.end_date >= %s
    """
    if not args.include_canceled:
        sql += " AND o.status <> 'CANCELED'"
    wanted = []
    if args.keywords:
        wanted = [k.strip() for k in args.keywords.replace("，", ",").split(",") if k.strip()]
        norms = sorted({normalize(k) for k in wanted})
        sql += " AND o.keyword_norm IN (" + ",".join(["%s"] * len(norms)) + ")"
        params += norms
    else:
        # GBK 长度在库里算：不用把整张排期表拉到本地
        sql += " AND LENGTH(CONVERT(o.keyword_norm USING gbk)) <= %s"
        params.append(args.max_bytes)
    sql += " ORDER BY o.keyword_norm, o.start_date"

    with connect() as conn:
        rows = query(conn, sql, params)

    today = date.today()
    for r in rows:
        r["state"] = status_of(r, today)
        r["period"] = f"{r['start_date']} ~ {r['end_date']}"
        r["kind"] = ("补量" if r["supplement"] else "订单") if r["sales_order_id"] else "自助包词"
        r["below_min"] = "是" if r["gbk_bytes"] is not None and r["gbk_bytes"] < args.min_sale_bytes else ""
        r["white"] = "是" if r["whitelisted"] else ""
        r["account"] = r["account_name"] or f"(账户 #{r['account_id']})"

    columns = [("keyword", "词"), ("gbk_bytes", "GBK字节"), ("below_min", "低于售卖下限"), ("white", "在白名单"),
               ("account", "购买账户"), ("account_id", "账户ID"), ("period", "投放时段"), ("state", "状态"),
               ("kind", "类型"), ("id", "排期ID"), ("sales_order_id", "CPT订单号"), ("qa_id", "问答ID")]
    scope = f"{args.start} ~ {args.end}"
    if wanted:
        print_table(rows, columns, f"指定词售出情况（{scope}）")
        sold = {r["keyword_norm"] for r in rows}
        unsold = [k for k in wanted if normalize(k) not in sold]
        print(f"\n已售 {len(sold)} 个；该时段未售出：{'、'.join(unsold) if unsold else '无'}")
    else:
        print_table(rows, columns, f"短词售出明细（≤{args.max_bytes} 字节，{scope}）")
        words = {r["keyword_norm"] for r in rows}
        live = {r["keyword_norm"] for r in rows if r["state"] == "投放中"}
        risky = sorted({r["keyword"] for r in rows if r["below_min"] and not r["white"]})
        print(f"\n共 {len(words)} 个短词、{len(rows)} 条排期；今天投放中 {len(live)} 个。")
        if risky:
            print(f"⚠ 低于售卖下限且不在白名单（需要核查）：{'、'.join(risky)}")
    if args.csv:
        write_csv(args.csv, rows, columns)
        print(f"已导出 {args.csv}")


if __name__ == "__main__":
    main()
