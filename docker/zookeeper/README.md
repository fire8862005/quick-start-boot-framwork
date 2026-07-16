# ZooKeeper 使用说明

## 1. 最小可运行单机示例

```powershell
docker compose up -d
```

镜像、容器名、端口和数据目录通过同目录 `.env` 调整。

## 2. Compose 多宿主机集群

集群模板位于 `cluster/`。三台 Linux 宿主机分别复制 `.env.cluster.example`，设置唯一的 `ZOOKEEPER_MY_ID`、主机名、容器名和数据目录，然后执行：

```bash
docker compose --env-file .env.cluster -f docker-compose-cluster.yml --profile zookeeper up -d
```

所有节点必须使用完全相同的 `ZOOKEEPER_SERVERS`，并互相开放 `2181/2888/3888`。

## 3. Helm 集群

Chart 位于 `cluster/helm/`，默认部署 3 个 StatefulSet Pod、Headless Service、客户端 Service、独立 data/datalog PVC 和 PDB。

## 4. 生产限制

Compose 版本不提供跨主机自动迁移。投产前必须完成磁盘容量、网络分区、滚动升级、快照恢复和少数节点故障演练。
