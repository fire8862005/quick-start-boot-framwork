#!/usr/bin/env bash
set -euo pipefail
: "${PULSAR_ZK_MY_ID:?PULSAR_ZK_MY_ID is required}"
: "${PULSAR_ZK_SERVERS:?PULSAR_ZK_SERVERS is required}"
mkdir -p /pulsar/data/zookeeper
printf '%s\n' "${PULSAR_ZK_MY_ID}" > /pulsar/data/zookeeper/myid
export PULSAR_PREFIX_dataDir=/pulsar/data/zookeeper
export PULSAR_PREFIX_clientPort=2181
bin/apply-config-from-env.py conf/zookeeper.conf
printf '%s\n' '4lw.commands.whitelist=ruok,mntr,conf,isro' >> conf/zookeeper.conf
for server in ${PULSAR_ZK_SERVERS}; do printf '%s\n' "${server}" >> conf/zookeeper.conf; done
exec bin/pulsar zookeeper
