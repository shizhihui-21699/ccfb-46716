#!/usr/bin/env bash
# 运行命名引擎自检（规则用例 + 名称反查往返 + CIP）
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
"$ROOT/build.sh"

if [ -x /opt/homebrew/opt/openjdk@17/bin/java ]; then JAVA_BIN=/opt/homebrew/opt/openjdk@17/bin/java; else JAVA_BIN=java; fi
exec "$JAVA_BIN" -Dfile.encoding=UTF-8 -cp "$ROOT/build/classes" org.ccfb.naming.SelfTest "$@"
