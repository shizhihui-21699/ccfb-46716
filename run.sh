#!/usr/bin/env bash
# 启动有机物命名工具后端 + 静态页面
# 用法: ./run.sh [端口]   （默认 8080，或环境变量 PORT）
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
PORT="${1:-${PORT:-8080}}"

# 若默认端口被占用，自动在 8080-8099 中寻找空闲端口
port_in_use() { nc -z 127.0.0.1 "$1" >/dev/null 2>&1; }
if port_in_use "$PORT"; then
  for p in $(seq 8080 8099); do
    if ! port_in_use "$p"; then echo "端口 $PORT 被占用，改用 $p"; PORT="$p"; break; fi
  done
fi

if [ -n "${JAVA:-}" ] && [ -x "$JAVA" ]; then
  JAVA_BIN="$JAVA"
elif [ -x /opt/homebrew/opt/openjdk@17/bin/java ]; then
  JAVA_BIN=/opt/homebrew/opt/openjdk@17/bin/java
elif command -v java >/dev/null 2>&1; then
  JAVA_BIN=java
else
  echo "ERROR: 未找到 java（需要 JDK 17+）" >&2; exit 1
fi

"$ROOT/build.sh"

export STATIC_DIR="${STATIC_DIR:-$ROOT/src/main/resources/static}"
echo "Starting Organic Naming Tool on http://localhost:$PORT"
exec "$JAVA_BIN" -Dfile.encoding=UTF-8 -cp "$ROOT/build/classes" org.ccfb.naming.web.Server "$PORT"
