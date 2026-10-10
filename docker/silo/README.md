# SILO 单机对象存储

## 最小运行示例

先检查同目录 `.env` 中的挂载路径和凭据，再在仓库根目录执行（公共网络只需创建一次；已有时跳过）：

```shell
docker network create common-net
cd docker/silo
docker compose config --quiet
docker compose up -d --wait
docker compose ps
```

S3 API：`http://127.0.0.1:39000`；控制台：`http://127.0.0.1:39001`。使用 `.env` 中的账号登录，创建私有 bucket `uploads`。默认开发账号为 `upload-compat-access` / `upload-compat-secret`，共享环境应替换，应用使用受限的独立账号。

## 示例说明

固定镜像版本为 `RELEASE.2026-09-16T00-00-00Z`；单节点单数据目录，支持持久化和健康检查，重启后数据保留。默认仅绑定本机，三套端口互不冲突。

宿主机运行的 Spring 应用可使用以下配置，并通过环境变量提供凭据：

```yaml
quick:
  start:
    boot:
      upload:
        enabled: true
        storage: s3
        s3:
          endpoint: http://127.0.0.1:39000
          region: us-east-1
          path-style: true
          bucket: uploads
          access-key: ${S3_ACCESS_KEY}
          secret-key: ${S3_SECRET_KEY}
          checksum-algorithm: SHA256
```

属性名和完整上传配置参见[仓库 README](../../README.md)。容器中的应用需加入 `common-net`，endpoint 改为 `http://silo:9000`。直传签名 URL 的 endpoint 必须是客户端可达地址；远程客户端不能使用服务名或 `127.0.0.1`。

SILO 是 PGSTY 维护的 MinIO fork，编排采用[官方标准镜像](https://silo.pgsty.com/download/)，自带 `mc`、`curl` 和 shell。服务端保留 `MINIO_ROOT_USER` / `MINIO_ROOT_PASSWORD`，由本目录 `SILO_ROOT_*` 映射。升级时替换固定镜像版本，不使用容器内自更新。

## 常用属性

| 配置 | 用途 |
| --- | --- |
| `SILO_IMAGE_REPOSITORY` / `SILO_IMAGE_TAG` | 镜像源与固定版本 |
| `SILO_CONTAINER_NAME` | 实例名称 |
| `SILO_BIND_ADDRESS` | 宿主机监听地址 |
| `SILO_API_PORT` / `SILO_CONSOLE_PORT` | API 与控制台端口 |
| `SILO_DATA_DIR` | 宿主机持久化路径，Linux 请改为实际绝对路径 |
| `COMMON_EXTERNAL_NETWORK` | 已存在的共享 Docker 网络 |

## 运维与进阶场景

```shell
docker compose logs --tail 100
docker compose restart
docker compose down
```

`down` 不删除 bind mount 数据，勿通过删除数据目录重置已有实例。当前是开发用单节点单盘，没有节点或磁盘冗余。生产集群、TLS 和备份恢复需独立规划；升级前备份并确认上游迁移要求。

浏览器直传需在 bucket 配置实际网页 origin 的 CORS，允许 PUT 和签名 URL 中所需的 checksum header；控制台 CORS 不等于 bucket CORS。直传仍由客户端直接上传到对象存储，应用仅管理任务与签名。

本项目兼容测试固定使用上述开发凭据，只应指向隔离测试实例。仓库根目录运行：

```shell
mvn -q -pl quick-start-boot-upload-s3 -am test -Dtest=S3StorageCompatibilityTest -Ds3.compat.endpoint=http://127.0.0.1:39000 -Ds3.compat.checksum-algorithm=SHA256 -Dfile.encoding=UTF-8
```

测试自建随机 bucket 并清理，仅验证所选版本与本地 HTTP 行为。修改开发凭据后不能直接使用此固定凭据测试。

2026-10-10 从本编排启动隔离实例，使用项目 AWS SDK v2 `2.31.78` 实测：SHA256、SHA1、CRC32、CRC32C 各 5 项，合计 20/20 通过。覆盖服务端发布/空对象/秒传、直传缺段拒绝/乱序/应用重启续传/重复完成、内容与签名篡改拒绝和中止。已验证控制台返回 HTML、健康检查与对象存储重启后数据保留。尚未验证浏览器 CORS、TLS、SSE/KMS 或集群高并发。

