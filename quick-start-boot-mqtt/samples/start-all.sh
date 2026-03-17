#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")"

# 这个脚本只负责同时拉起 4 个 sample，本身不会启动 broker。
# 如果你还没有本机 broker，请先按 README 里的 docker run 命令准备 mosquitto。

(cd pv3 && mvn spring-boot:run) &
(cd pv5 && mvn spring-boot:run) &
(cd siv3 && mvn spring-boot:run) &
(cd siv5 && mvn spring-boot:run) &

wait
