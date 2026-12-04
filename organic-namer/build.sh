#!/usr/bin/env bash
# 编译并打包有机化合物命名工具（仅需 JDK 17+，无第三方依赖）
set -euo pipefail
cd "$(dirname "$0")"
export JAVA_HOME="${JAVA_HOME:-}"
JAVAC=javac; JAR=jar; JAVA=java
if [ -n "${JAVA_HOME:-}" ]; then JAVAC="$JAVA_HOME/bin/javac"; JAR="$JAVA_HOME/bin/jar"; JAVA="$JAVA_HOME/bin/java"; fi

echo ">> 编译主程序"
find src/main/java -name '*.java' > sources.txt
rm -rf out
"$JAVAC" -encoding UTF-8 -d out @sources.txt

echo ">> 编译测试"
"$JAVAC" -encoding UTF-8 -cp out -d out src/test/java/org/chem/namer/*.java

echo ">> 运行命名规则测试"
"$JAVA" -cp out org.chem.namer.NamingTests

echo ">> 打包可执行 jar"
"$JAR" --create --file organic-namer.jar --main-class org.chem.namer.web.WebServer -C out .
echo ">> 完成：java -jar organic-namer.jar [端口] [web目录]"
