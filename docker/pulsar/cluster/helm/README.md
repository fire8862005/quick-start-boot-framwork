# Pulsar Helm 集群

默认部署 3 个 ZooKeeper、3 个 BookKeeper、2 个 Broker 和一个幂等 metadata 初始化 Job。

```powershell
helm upgrade --install pulsar . -n middleware --create-namespace -f values-production.yaml
```

TLS Secret 需包含 `ca.crt`、`tls.crt`、`tls.key`；认证 Secret 需包含 `token-secret.key` 和 `broker-token`。BookKeeper journal 推荐使用低延迟独立磁盘，不能与 ledgers 共用同一慢速卷。
