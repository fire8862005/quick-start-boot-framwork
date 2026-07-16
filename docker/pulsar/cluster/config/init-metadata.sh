#!/usr/bin/env bash
set -euo pipefail
marker="/admin/clusters/${PULSAR_CLUSTER_NAME}"
if bin/pulsar zookeeper-shell -server "${PULSAR_ZOOKEEPER_SERVERS%%,*}" get "${marker}" >/tmp/pulsar-metadata-check.log 2>&1; then
  echo "Pulsar metadata already exists for ${PULSAR_CLUSTER_NAME}"
  exit 0
fi
exec bin/pulsar initialize-cluster-metadata \
  --cluster "${PULSAR_CLUSTER_NAME}" \
  --metadata-store "${PULSAR_METADATA_STORE}" \
  --configuration-metadata-store "${PULSAR_CONFIGURATION_METADATA_STORE}" \
  --web-service-url "${PULSAR_WEB_SERVICE_URL}" \
  --broker-service-url "${PULSAR_BROKER_SERVICE_URL}"
