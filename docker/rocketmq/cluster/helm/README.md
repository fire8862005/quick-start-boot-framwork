# RocketMQ Helm 集群

该 Chart 部署 2 个 NameServer 和 3 个 DLedger Broker 副本。

```powershell
helm upgrade --install rocketmq . -n middleware --create-namespace -f values-production.yaml
```

投产前必须确认客户端能解析 Broker 发布的 Kubernetes DNS，并完成 leader 切换、磁盘故障、滚动升级和消息一致性验证。
