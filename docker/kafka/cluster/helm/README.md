# Kafka Helm 集群

该 Chart 部署 3 个同时承担 broker/controller 的 KRaft 节点。

```powershell
helm install kafka . -n middleware --create-namespace
```

生产安装前必须设置 StorageClass、资源限制和 `tls.existingSecret`：

```powershell
helm upgrade --install kafka . -n middleware -f values-production.yaml
```

TLS Secret 需提供 Kafka 使用的 keystore、truststore 和对应凭据文件。正式投产前还必须在目标集群完成故障注入、滚动升级和数据恢复演练。
