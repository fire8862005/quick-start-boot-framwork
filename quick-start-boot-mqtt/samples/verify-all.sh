#!/usr/bin/env bash
set -euo pipefail

samples=(
  "pv3 18081 false"
  "pv5 18082 false"
  "siv3 18083 true"
  "siv5 18084 true"
)

for sample in "${samples[@]}"; do
  set -- $sample
  name="$1"
  port="$2"
  need_start="$3"
  base="http://localhost:${port}/sample"

  echo "==== ${name} summary ===="
  curl -s "${base}/summary"
  echo

  if [[ "$need_start" == "true" ]]; then
    echo "==== ${name} lifecycle start ===="
    curl -s -X POST "${base}/lifecycle/start"
    echo
  fi

  echo "==== ${name} protocol send ===="
  curl -s -X POST "${base}/protocol/send?deviceId=demo-${name}&body=hello-${name}"
  echo
  sleep 1

  echo "==== ${name} received ===="
  curl -s "${base}/received"
  echo

  echo "==== ${name} failures ===="
  curl -s "${base}/failures"
  echo
done
