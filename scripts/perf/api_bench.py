"""接口级压测：登录后多次调用模拟检索接口，统计耗时。只用标准库。

用法：
    python scripts/perf/api_bench.py --base http://127.0.0.1:18080 --query 眼霜什么牌子好 --runs 5
账号默认用演示数据里的 demo（密码见 docs/启动指南.md），也可用 --user/--password 或环境变量 PHOEBE_USER/PHOEBE_PASSWORD 指定。
"""
import argparse
import json
import os
import statistics
import time
import urllib.request


def post(url, body, token=None):
    req = urllib.request.Request(url, data=json.dumps(body).encode("utf-8"), method="POST",
                                 headers={"Content-Type": "application/json"})
    if token:
        req.add_header("Authorization", "Bearer " + token)
    with urllib.request.urlopen(req, timeout=300) as resp:
        return json.loads(resp.read().decode("utf-8"))


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--base", default="http://127.0.0.1:8080")
    p.add_argument("--user", default=os.environ.get("PHOEBE_USER", "demo"))
    p.add_argument("--password", default=os.environ.get("PHOEBE_PASSWORD", "demo123"))
    p.add_argument("--query", default="眼霜什么牌子好")
    p.add_argument("--device", default="MOBILE")
    p.add_argument("--runs", type=int, default=5)
    args = p.parse_args()

    token = post(args.base + "/api/auth/login", {"username": args.user, "password": args.password})["data"]["token"]
    body = {"query": args.query, "device": args.device, "channel": "ZHIDAO"}
    costs = []
    candidates = 0
    for _ in range(args.runs):
        t0 = time.perf_counter()
        data = post(args.base + "/api/simulator/search", body, token)["data"]
        costs.append((time.perf_counter() - t0) * 1000)
        candidates = len(data.get("auction") or [])
    print(f"query={args.query} device={args.device} 竞价候选数={candidates} runs={args.runs}")
    print(f"耗时 ms：min={min(costs):,.0f} median={statistics.median(costs):,.0f} max={max(costs):,.0f}")


if __name__ == "__main__":
    main()
