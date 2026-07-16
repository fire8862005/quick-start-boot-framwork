#!/usr/bin/env bash
set -euo pipefail

: "${ROCKETMQ_BROKER_ADVERTISED_HOST:?ROCKETMQ_BROKER_ADVERTISED_HOST is required}"
: "${ROCKETMQ_DLEDGER_SELF_ID:?ROCKETMQ_DLEDGER_SELF_ID is required}"
: "${ROCKETMQ_DLEDGER_PEERS:?ROCKETMQ_DLEDGER_PEERS is required}"
: "${ROCKETMQ_NAMESRV_ADDR:?ROCKETMQ_NAMESRV_ADDR is required}"

case "${ROCKETMQ_DLEDGER_SELF_ID}" in
  n0|n1|n2) ;;
  *) echo "ROCKETMQ_DLEDGER_SELF_ID must be n0, n1 or n2" >&2; exit 1 ;;
esac

sed \
  -e "s|__BROKER_ADVERTISED_HOST__|${ROCKETMQ_BROKER_ADVERTISED_HOST}|g" \
  -e "s|__DLEDGER_SELF_ID__|${ROCKETMQ_DLEDGER_SELF_ID}|g" \
  -e "s|__DLEDGER_PEERS__|${ROCKETMQ_DLEDGER_PEERS}|g" \
  -e "s|__NAMESRV_ADDR__|${ROCKETMQ_NAMESRV_ADDR}|g" \
  /opt/quick-start/broker-dledger.conf.template > /home/rocketmq/broker-dledger.conf

exec sh mqbroker -c /home/rocketmq/broker-dledger.conf
