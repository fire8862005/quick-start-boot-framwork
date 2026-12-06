# QuickCache 示例

> 以下所有命令均默认在**仓库根目录**执行。首次在干净本地 Maven 仓库运行前，请先安装本聚合内的依赖模块。

## 最小运行（纯本地 Caffeine）

先安装依赖模块，再以默认 `local` profile 启动（只启用 Caffeine，不依赖 Redis，服务端口为 `18087`）：

```powershell
# 仓库根目录执行：先将同仓库缓存模块安装到本地 Maven 仓库
mvn -f quick-start-boot-cache\pom.xml -pl sample -am install -DskipTests
# 仓库根目录执行：启动示例服务（默认 local profile）
mvn -f quick-start-boot-cache\sample\pom.xml spring-boot:run
```

建议依次调用：

```text
GET    /sample/cache/summary
GET    /sample/cache/users/1
GET    /sample/cache/users/1
GET    /sample/cache/users/1/async
GET    /sample/cache/stocks/1001
GET    /sample/cache/stocks/1001/peek
GET    /sample/cache/events
```

用户接口展示同步注解、`CompletionStage`、写入和删除；库存接口展示编程式 `QuickCacheGateway`；事件接口展示缓存阶段和结果。

## 集群运行（Caffeine + Redisson）

准备 Redis 后，在**仓库根目录**安装含 `redisson` profile 的依赖并启动：

```powershell
# 仓库根目录执行
mvn -f quick-start-boot-cache\pom.xml -pl sample -am install -DskipTests -Predisson
mvn -f quick-start-boot-cache\sample\pom.xml spring-boot:run -Predisson -Dspring-boot.run.profiles=redisson
```

`application-redisson.yml` 会开启本地与远程双层缓存、令牌租约和失效广播。回源、显式写入和删除共用同一业务键租约；远程写入成功后才更新本地缓存。

## 代码位置

```text
src/main/java/org/dw/cache/sample/controller  HTTP 入口
src/main/java/org/dw/cache/sample/service     注解与编程式示例
src/main/java/org/dw/cache/sample/listener    事件记录
src/main/resources/application.yml            本地默认配置
src/main/resources/application-redisson.yml   Redis 集群配置
```

## 测试

在**仓库根目录**执行：

```powershell
mvn -f quick-start-boot-cache\pom.xml -pl sample -am test
```
