#!/usr/bin/env bash
# 编译有机物命名工具（零第三方依赖，仅需 JDK 17+）
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"

if [ -n "${JAVAC:-}" ] && [ -x "$JAVAC" ]; then
  JAVA_BIN="${JAVA:-$(dirname "$JAVAC")/java}"
else
  if [ -x /opt/homebrew/opt/openjdk@17/bin/javac ]; then
    JAVAC=/opt/homebrew/opt/openjdk@17/bin/javac
    JAVA_BIN=/opt/homebrew/opt/openjdk@17/bin/java
  elif command -v javac >/dev/null 2>&1; then
    JAVAC=javac
    JAVA_BIN=java
  else
    echo "ERROR: 未找到 JDK 17+，请安装 JDK 或设置 JAVAC 环境变量" >&2
    exit 1
  fi
fi

mkdir -p "$ROOT/build/classes"
find "$ROOT/src/main/java" -name '*.java' > "$ROOT/build/sources.txt"
"$JAVAC" -encoding UTF-8 --release 17 -d "$ROOT/build/classes" @"$ROOT/build/sources.txt"

# 自检类与主代码同树，一并编译
echo "BUILD OK -> $ROOT/build/classes"
