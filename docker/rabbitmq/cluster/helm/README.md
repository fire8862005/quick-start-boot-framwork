# RabbitMQ Helm 集群

认证 Secret 必须包含 `erlang-cookie`、`default-user`、`default-pass`。TLS Secret 必须包含 `ca_certificate.pem`、`server_certificate.pem`、`server_key.pem`。

```powershell
helm upgrade --install rabbitmq . -n middleware --create-namespace -f values-production.yaml
```

默认队列类型为 quorum queue。投产前必须验证证书 SAN、网络分区行为、滚动升级和队列副本恢复。
