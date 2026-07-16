# ZooKeeper Helm 集群

默认部署 3 节点 ensemble，并将 data 与 datalog 分别持久化。

```powershell
helm upgrade --install zookeeper . -n middleware --create-namespace -f values-production.yaml
```

生产环境必须替换 StorageClass 和资源规格，并确保三个 Pod 分布在不同 Kubernetes 节点。
