#!/usr/bin/env bash
# 启动服务：./run.sh [端口，默认 8080]
set -euo pipefail
cd "$(dirname "$0")"
PORT="${1:-8080}"
if [ ! -d out ]; then ./build.sh; fi
java -cp out org.chem.namer.web.WebServer "$PORT" "$PWD/web"
