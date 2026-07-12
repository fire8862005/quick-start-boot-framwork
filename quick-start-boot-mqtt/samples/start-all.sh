#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")"

# 先从 MQTT 聚合根安装当前版本，保证两个独立 sample 能解析 v3 / v5 内部依赖。
mvn -f ../pom.xml -DskipTests install

# 随后同时拉起 v3 / v5 两个 sample，本身不会启动 broker。
# 如果你还没有本机 broker，请先按 README 里的 docker run 命令准备 mosquitto。

(cd v3 && mvn spring-boot:run) &
(cd v5 && mvn spring-boot:run) &

wait
