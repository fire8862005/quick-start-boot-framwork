# jpa-sample

这个示例展示两件事：

- 业务如何直接使用原生 `JpaRepository`
- `quick-start-boot-orm-jpa-starter` 如何把审计上下文接到 JPA 审计链路

## 运行方式

```powershell
cd quick-start-boot-orm\samples\jpa-sample
mvn spring-boot:run
```

也可以直接执行：

```powershell
start.bat
```

启动后可以访问：

- `GET http://localhost:8081/orders/bootstrap`
- `GET http://localhost:8081/orders`

## 快速验证

先初始化一条数据：

```powershell
curl http://localhost:8081/orders/bootstrap
```

然后查询全部数据：

```powershell
curl http://localhost:8081/orders
```

## 审计链路

当前示例的审计链路是：

1. `SampleAuditConfiguration` 提供 `AuditContextProvider`
2. `quick-start-boot-orm-jpa-starter` 自动注册 `AuditorAware`
3. `OrderEntity` 上的 `@CreatedBy / @CreatedDate / @LastModifiedBy / @LastModifiedDate` 自动填值
4. 控制器返回结果里可以直接看到 `createBy / createTime / updateBy / updateTime`

你可以重点观察以下字段：

- `createBy`
- `createTime`
- `updateBy`
- `updateTime`

它们的值来自 `SampleAuditConfiguration` 中提供的 `AuditContextProvider`。
