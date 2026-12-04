#!/usr/bin/env bash
# 报表接口耗时：登录 demo（账户 1，日报 54.75 万行）后多次请求 /api/reports，打印每种查询的耗时中位数。
# 用法：BASE=http://127.0.0.1:18080 RUNS=7 bash scripts/perf/report_bench.sh
set -euo pipefail
BASE=${BASE:-http://127.0.0.1:8080}
RUNS=${RUNS:-7}
TOKEN=$(curl -s -X POST "$BASE/api/auth/login" -H "Content-Type: application/json" \
  -d '{"username":"demo","password":"demo123"}' | python3 -c 'import sys,json;print(json.load(sys.stdin)["data"]["token"])')

bench() {
  local name=$1 qs=$2
  curl -s -o /dev/null -H "Authorization: Bearer $TOKEN" "$BASE/api/reports?$qs"   # 预热
  local times=()
  for _ in $(seq "$RUNS"); do
    times+=("$(curl -s -o /dev/null -w '%{time_total}' -H "Authorization: Bearer $TOKEN" "$BASE/api/reports?$qs")")
  done
  printf '%s\n' "${times[@]}" | sort -n | awk -v n="$name" '{a[NR]=$1} END {printf "%-28s median %6.0f ms  (min %4.0f, max %4.0f)\n", n, a[int((NR+1)/2)]*1000, a[1]*1000, a[NR]*1000}'
}

bench "计划报表·近30天"        "level=PLAN&from=2026-11-01&to=2026-11-30"
bench "问答报表·近30天"        "level=QA&from=2026-11-01&to=2026-11-30"
bench "计划报表·全年·移动·知道" "level=PLAN&from=2025-12-01&to=2026-11-30&device=MOBILE&flow=ZHIDAO"
