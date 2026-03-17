# mybatis-plus-sample

这个示例展示两件事：

- 业务如何直接使用原生 `BaseMapper`
- `quick-start-boot-orm-mybatis-plus-starter` 如何把审计上下文接到 `MetaObjectHandler`

## 运行方式

```powershell
cd quick-start-boot-orm\samples\mybatis-plus-sample
mvn spring-boot:run
```

也可以直接执行：

```powershell
start.bat
```

启动后可以访问：

- `GET http://localhost:8082/tasks/bootstrap`
- `GET http://localhost:8082/tasks`

## 快速验证

先初始化一条数据：

```powershell
curl http://localhost:8082/tasks/bootstrap
```

然后查询全部数据：

```powershell
curl http://localhost:8082/tasks
```

## 审计链路

当前示例的审计链路是：

1. `SampleAuditConfiguration` 提供 `AuditContextProvider`
2. `quick-start-boot-orm-mybatis-plus-starter` 自动注册 `MetaObjectHandler`
3. `SyncTaskPo` 的 `createBy / createTime / updateBy / updateTime` 自动填值
4. 控制器返回结果里可以直接看到填充后的审计字段

你可以重点观察以下字段：

- `createBy`
- `createTime`
- `updateBy`
- `updateTime`

这些字段是通过 starter 自动注册的 `MetaObjectHandler` 写进去的。
