"""运营脚本公共部分：连库（只读查询）与输出（终端表格 / CSV / Excel）。

连接参数与应用一致，走环境变量：MYSQL_HOST、MYSQL_PORT、MYSQL_DB、MYSQL_USER、MYSQL_PASSWORD。
密码只从环境变量读，不接受命令行参数（命令行会留在 shell 历史和进程列表里）。
建议给脚本单独建只读账号：
    CREATE USER 'phoebe_ro'@'%' IDENTIFIED BY '...';
    GRANT SELECT ON phoebe.* TO 'phoebe_ro'@'%';
"""
import csv
import os
import unicodedata
from contextlib import contextmanager
from decimal import Decimal

import pymysql


@contextmanager
def connect():
    conn = pymysql.connect(
        host=os.environ.get("MYSQL_HOST", "127.0.0.1"),
        port=int(os.environ.get("MYSQL_PORT", "3306")),
        user=os.environ.get("MYSQL_USER", "root"),
        password=os.environ.get("MYSQL_PASSWORD", ""),
        database=os.environ.get("MYSQL_DB", "phoebe"),
        charset="utf8mb4",
        cursorclass=pymysql.cursors.DictCursor,
        read_timeout=300,
    )
    try:
        with conn.cursor() as cur:
            # 运营脚本只读：会话级只读事务，误写会直接报错；超过 5 分钟的查询由 MySQL 终止
            cur.execute("SET SESSION TRANSACTION READ ONLY")
            cur.execute("SET SESSION MAX_EXECUTION_TIME = 300000")
        yield conn
    finally:
        conn.close()


def query(conn, sql, params=None):
    with conn.cursor() as cur:
        cur.execute(sql, params or ())
        return cur.fetchall()


def _width(s):
    """终端显示宽度：中文等全角字符占 2 列。"""
    return sum(2 if unicodedata.east_asian_width(ch) in "WF" else 1 for ch in s)


def _fmt(v):
    if isinstance(v, Decimal):
        return f"{v:,.2f}"
    if isinstance(v, float):
        return f"{v:,.2f}"
    return "" if v is None else str(v)


def print_table(rows, columns, title=None):
    """columns: [(key, 表头), ...]"""
    if title:
        print(f"\n== {title}")
    if not rows:
        print("（无数据）")
        return
    cells = [[_fmt(r.get(k)) for k, _ in columns] for r in rows]
    heads = [h for _, h in columns]
    widths = [max(_width(heads[i]), *(_width(c[i]) for c in cells)) for i in range(len(columns))]

    def line(values):
        return "  ".join(v + " " * (widths[i] - _width(v)) for i, v in enumerate(values))

    print(line(heads))
    print("  ".join("-" * w for w in widths))
    for c in cells:
        print(line(c))


def write_csv(path, rows, columns):
    # utf-8-sig：Excel 直接双击打开不乱码
    with open(path, "w", newline="", encoding="utf-8-sig") as f:
        w = csv.writer(f)
        w.writerow([h for _, h in columns])
        for r in rows:
            w.writerow([r.get(k) for k, _ in columns])


def write_xlsx(path, sheets):
    """sheets: [(sheet 名, rows, columns), ...]"""
    from openpyxl import Workbook
    from openpyxl.styles import Font

    wb = Workbook()
    wb.remove(wb.active)
    for name, rows, columns in sheets:
        ws = wb.create_sheet(name[:31])
        ws.append([h for _, h in columns])
        for cell in ws[1]:
            cell.font = Font(bold=True)
        for r in rows:
            ws.append([float(v) if isinstance(v, Decimal) else v for v in (r.get(k) for k, _ in columns)])
        for i, (_, h) in enumerate(columns, start=1):
            ws.column_dimensions[ws.cell(row=1, column=i).column_letter].width = max(10, _width(h) + 2)
        ws.freeze_panes = "A2"
    wb.save(path)
