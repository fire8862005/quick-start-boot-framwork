#!/usr/bin/env bash
set -euo pipefail

: "${RABBITMQ_NODENAME:?RABBITMQ_NODENAME is required}"
: "${RABBITMQ_CLUSTER_NODE_1:?RABBITMQ_CLUSTER_NODE_1 is required}"
: "${RABBITMQ_CLUSTER_NODE_2:?RABBITMQ_CLUSTER_NODE_2 is required}"
: "${RABBITMQ_CLUSTER_NODE_3:?RABBITMQ_CLUSTER_NODE_3 is required}"

for required_file in erlang-cookie default-user default-pass ca_certificate.pem server_certificate.pem server_key.pem; do
  test -s "/run/secrets/rabbitmq/${required_file}" || {
    echo "Missing RabbitMQ secret file: ${required_file}" >&2
    exit 1
  }
done

install -o rabbitmq -g rabbitmq -m 600 /run/secrets/rabbitmq/erlang-cookie /var/lib/rabbitmq/.erlang.cookie
sed \
  -e "s|__CLUSTER_NODE_1__|${RABBITMQ_CLUSTER_NODE_1}|g" \
  -e "s|__CLUSTER_NODE_2__|${RABBITMQ_CLUSTER_NODE_2}|g" \
  -e "s|__CLUSTER_NODE_3__|${RABBITMQ_CLUSTER_NODE_3}|g" \
  /opt/quick-start/rabbitmq.conf.template > /etc/rabbitmq/rabbitmq.conf

exec docker-entrypoint.sh rabbitmq-server
