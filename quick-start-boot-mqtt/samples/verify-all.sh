#!/usr/bin/env bash
set -euo pipefail

samples=(
  "v3 18081"
  "v5 18082"
)

for sample in "${samples[@]}"; do
  set -- $sample
  name="$1"
  port="$2"
  base="http://localhost:${port}/sample"

  echo "==== ${name} summary ===="
  curl -s "${base}/summary"
  echo

  echo "==== ${name} protocol send ===="
  curl -s -X POST "${base}/protocol/send?deviceId=demo-${name}&body=hello-${name}"
  echo

  echo "==== ${name} raw subscribe ===="
  curl -s -X POST "${base}/raw/subscribe?topic=sample/${name}/raw&qos=1"
  echo

  echo "==== ${name} raw publish ===="
  curl -s -X POST "${base}/raw/publish?deviceId=raw-${name}&body=raw-hello-${name}"
  echo
  sleep 1

  echo "==== ${name} received ===="
  curl -s "${base}/received"
  echo

  echo "==== ${name} failures ===="
  curl -s "${base}/failures"
  echo
done
