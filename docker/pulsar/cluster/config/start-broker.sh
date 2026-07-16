#!/usr/bin/env bash
set -euo pipefail
for required_file in ca.crt tls.crt tls.key; do
  test -s "/run/secrets/pulsar-tls/${required_file}" || { echo "Missing Pulsar TLS file: ${required_file}" >&2; exit 1; }
done
for required_file in token-secret.key broker-token; do
  test -s "/run/secrets/pulsar-auth/${required_file}" || { echo "Missing Pulsar auth file: ${required_file}" >&2; exit 1; }
done
export PULSAR_PREFIX_clusterName="${PULSAR_CLUSTER_NAME}"
export PULSAR_PREFIX_advertisedAddress="${PULSAR_BROKER_HOSTNAME}"
export PULSAR_PREFIX_metadataStoreUrl="${PULSAR_METADATA_STORE}"
export PULSAR_PREFIX_configurationMetadataStoreUrl="${PULSAR_CONFIGURATION_METADATA_STORE}"
export PULSAR_PREFIX_brokerServicePort=
export PULSAR_PREFIX_webServicePort=
export PULSAR_PREFIX_brokerServicePortTls=6651
export PULSAR_PREFIX_webServicePortTls=8443
export PULSAR_PREFIX_tlsEnabled=true
export PULSAR_PREFIX_tlsCertificateFilePath=/run/secrets/pulsar-tls/tls.crt
export PULSAR_PREFIX_tlsKeyFilePath=/run/secrets/pulsar-tls/tls.key
export PULSAR_PREFIX_tlsTrustCertsFilePath=/run/secrets/pulsar-tls/ca.crt
export PULSAR_PREFIX_authenticationEnabled=true
export PULSAR_PREFIX_authorizationEnabled=true
export PULSAR_PREFIX_authenticationProviders=org.apache.pulsar.broker.authentication.AuthenticationProviderToken
export PULSAR_PREFIX_tokenSecretKey=file:///run/secrets/pulsar-auth/token-secret.key
export PULSAR_PREFIX_brokerClientAuthenticationPlugin=org.apache.pulsar.client.impl.auth.AuthenticationToken
export PULSAR_PREFIX_brokerClientAuthenticationParameters=file:///run/secrets/pulsar-auth/broker-token
export PULSAR_PREFIX_managedLedgerDefaultEnsembleSize=3
export PULSAR_PREFIX_managedLedgerDefaultWriteQuorum=3
export PULSAR_PREFIX_managedLedgerDefaultAckQuorum=2
bin/apply-config-from-env.py conf/broker.conf
exec bin/pulsar broker
