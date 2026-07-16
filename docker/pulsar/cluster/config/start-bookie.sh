#!/usr/bin/env bash
set -euo pipefail
: "${PULSAR_BOOKIE_HOSTNAME:?PULSAR_BOOKIE_HOSTNAME is required}"
: "${PULSAR_METADATA_STORE:?PULSAR_METADATA_STORE is required}"
export PULSAR_PREFIX_advertisedAddress="${PULSAR_BOOKIE_HOSTNAME}"
export PULSAR_PREFIX_metadataServiceUri="metadata-store:${PULSAR_METADATA_STORE}"
export PULSAR_PREFIX_journalDirectory=/pulsar/data/bookkeeper/journal
export PULSAR_PREFIX_ledgerDirectories=/pulsar/data/bookkeeper/ledgers
bin/apply-config-from-env.py conf/bookkeeper.conf
exec bin/pulsar bookie
