#!/usr/bin/env bash
# Phoebe 隧道守护（R730，systemd 用户服务 phoebe-tunnel 运行它）：
#   - 启动 cloudflared quick tunnel → 127.0.0.1:8090；cloudflared 退出就整个脚本退出，由 systemd 重启
#   - 隧道地址变了就 POST 给 Pages 固定入口（/__tunnel），每 10 分钟再同步一次防止漏发
# 需要 /data/phoebe/.env 里的 PHOEBE_PAGES_URL 和 PHOEBE_TUNNEL_TOKEN（与 Pages 密钥 SET_TOKEN 相同）。
set -u
DIR=/data/phoebe
LOG=$DIR/logs/tunnel.log
SYNC_LOG=$DIR/logs/tunnel_sync.log
mkdir -p "$DIR/logs"
: > "$LOG"

/data/bin/cloudflared tunnel --no-autoupdate --url http://127.0.0.1:8090 >> "$LOG" 2>&1 &
PID=$!
trap 'kill "$PID" 2>/dev/null' EXIT HUP INT TERM
echo "$(date '+%F %T') 启动隧道 pid=$PID" >> "$SYNC_LOG"

LAST=""; N=0
while kill -0 "$PID" 2>/dev/null; do
    URL=$(grep -o 'https://[a-z0-9-]*\.trycloudflare\.com' "$LOG" | grep -v 'api\.trycloudflare' | tail -n 1)
    N=$((N + 1)); [ $((N % 60)) -eq 0 ] && LAST=""      # 10 秒一圈，60 圈 = 10 分钟
    if [ -n "$URL" ] && [ "$URL" != "$LAST" ] && [ -n "${PHOEBE_PAGES_URL:-}" ] && [ -n "${PHOEBE_TUNNEL_TOKEN:-}" ]; then
        if curl -fsS -m 15 -X POST "$PHOEBE_PAGES_URL/__tunnel" \
                -H "X-Tunnel-Token: $PHOEBE_TUNNEL_TOKEN" -H "Content-Type: application/json" \
                -d "{\"url\":\"$URL\"}" >/dev/null 2>>"$SYNC_LOG"; then
            [ "$URL" != "$(cat "$DIR/.tunnel_url" 2>/dev/null)" ] && echo "$(date '+%F %T') 已同步 $URL" >> "$SYNC_LOG"
            echo "$URL" > "$DIR/.tunnel_url"
            LAST=$URL
        fi
    fi
    sleep 10
done
echo "$(date '+%F %T') cloudflared 退出，等待 systemd 重启" >> "$SYNC_LOG"
exit 1
