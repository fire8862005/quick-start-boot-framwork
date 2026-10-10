# MINIO 单机对象存储

## 最小运行示例

先检查同目录 `.env` 中的挂载路径和凭据，再在仓库根目录执行（公共网络只需创建一次；已有时跳过）：

```shell
docker network create common-net
cd docker/minio
docker compose config --quiet
docker compose up -d --wait
docker compose ps
```

S3 API：`http://127.0.0.1:19000`；控制台：`http://127.0.0.1:19001`。使用 `.env` 中的账号登录，创建私有 bucket `uploads`。默认开发账号为 `upload-compat-access` / `upload-compat-secret`，共享环境应替换，应用使用受限的独立账号。

## 示例说明

固定镜像版本为 `RELEASE.2025-09-07T16-13-09Z`；单节点单数据目录，支持持久化和健康检查，重启后数据保留。默认仅绑定本机，三套端口互不冲突。

宿主机运行的 Spring 应用可使用以下配置，并通过环境变量提供凭据：

```yaml
quick:
  start:
    boot:
      upload:
        enabled: true
        storage: s3
        s3:
          endpoint: http://127.0.0.1:19000
          region: us-east-1
          path-style: true
          bucket: uploads
          access-key: ${S3_ACCESS_KEY}
          secret-key: ${S3_SECRET_KEY}
          checksum-algorithm: SHA256
```

属性名和完整上传配置参见[仓库 README](../../README.md)。容器中的应用需加入 `common-net`，endpoint 改为 `http://minio:9000`。直传签名 URL 的 endpoint 必须是客户端可达地址；远程客户端不能使用服务名或 `127.0.0.1`。

此 MinIO 版本的控制台功能以镜像实际提供内容为准；也可用镜像内 `mc` 管理 bucket。

## 常用属性

| 配置 | 用途 |
| --- | --- |
| `MINIO_IMAGE_REPOSITORY` / `MINIO_IMAGE_TAG` | 镜像源与固定版本 |
| `MINIO_CONTAINER_NAME` | 实例名称 |
| `MINIO_BIND_ADDRESS` | 宿主机监听地址 |
| `MINIO_API_PORT` / `MINIO_CONSOLE_PORT` | API 与控制台端口 |
| `MINIO_DATA_DIR` | 宿主机持久化路径，Linux 请改为实际绝对路径 |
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
mvn -q -pl quick-start-boot-upload-s3 -am test -Dtest=S3StorageCompatibilityTest -Ds3.compat.endpoint=http://127.0.0.1:19000 -Ds3.compat.checksum-algorithm=SHA256 -Dfile.encoding=UTF-8
```

测试自建随机 bucket 并清理，仅验证所选版本与本地 HTTP 行为。修改开发凭据后不能直接使用此固定凭据测试。

