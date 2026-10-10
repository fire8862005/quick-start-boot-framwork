# RUSTFS 单机对象存储

## 最小运行示例

先检查同目录 `.env` 中的挂载路径和凭据，再在仓库根目录执行（公共网络只需创建一次；已有时跳过）：

```shell
docker network create common-net
cd docker/rustfs
docker compose config --quiet
docker compose up -d --wait
docker compose ps
```

S3 API：`http://127.0.0.1:29000`；控制台：`http://127.0.0.1:29001/rustfs/console/`（根路径是 S3 路由，匿名访问返回 `403`）。使用 `.env` 中的账号登录，创建私有 bucket `uploads`。默认开发账号为 `upload-compat-access` / `upload-compat-secret`，共享环境应替换，应用使用受限的独立账号。

## 示例说明

固定镜像版本为 `1.0.1`；单节点单数据目录，支持持久化和健康检查，重启后数据保留。默认仅绑定本机，三套端口互不冲突。

宿主机运行的 Spring 应用可使用以下配置，并通过环境变量提供凭据：

```yaml
quick:
  start:
    boot:
      upload:
        enabled: true
        storage: s3
        s3:
          endpoint: http://127.0.0.1:29000
          region: us-east-1
          path-style: true
          bucket: uploads
          access-key: ${S3_ACCESS_KEY}
          secret-key: ${S3_SECRET_KEY}
          checksum-algorithm: SHA256
```

属性名和完整上传配置参见[仓库 README](../../README.md)。容器中的应用需加入 `common-net`，endpoint 改为 `http://rustfs:9000`。直传签名 URL 的 endpoint 必须是客户端可达地址；远程客户端不能使用服务名或 `127.0.0.1`。

RustFS 以 UID/GID `10001` 运行。编排中的一次性 `rustfs-permissions` 服务仅设置挂载根目录的所有者，不递归修改已有文件；迁移旧数据时应另行检查文件权限。数据和日志分别持久化。当前 `1.0.1` 的 `ListParts` 缺少 checksum 字段，因此本项目服务端上传可用，直传完成会被完整性校验拒绝；改算法或 SDK 不能解决。

## 常用属性

| 配置 | 用途 |
| --- | --- |
| `RUSTFS_IMAGE_REPOSITORY` / `RUSTFS_IMAGE_TAG` | 镜像源与固定版本 |
| `RUSTFS_CONTAINER_NAME` | 实例名称 |
| `RUSTFS_BIND_ADDRESS` | 宿主机监听地址 |
| `RUSTFS_API_PORT` / `RUSTFS_CONSOLE_PORT` | API 与控制台端口 |
| `RUSTFS_DATA_DIR` | 宿主机持久化路径，Linux 请改为实际绝对路径 |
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
mvn -q -pl quick-start-boot-upload-s3 -am test -Dtest=S3StorageCompatibilityTest -Ds3.compat.endpoint=http://127.0.0.1:29000 -Ds3.compat.checksum-algorithm=SHA256 -Dfile.encoding=UTF-8
```

测试自建随机 bucket 并清理，仅验证所选版本与本地 HTTP 行为。修改开发凭据后不能直接使用此固定凭据测试。

