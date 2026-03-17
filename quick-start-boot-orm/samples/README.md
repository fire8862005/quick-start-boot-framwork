# quick-start-boot-orm samples

`samples` 是 `quick-start-boot-orm` 的独立示例工程集合，用来验证三类最常见接入路径：

- `jpa-sample`
  - 展示 `quick-start-boot-orm-jpa-starter`
  - 展示 JPA 审计链路
- `mybatis-plus-sample`
  - 展示 `quick-start-boot-orm-mybatis-plus-starter`
  - 展示 MyBatis Plus 审计填充链路
- `bean-searcher-sample`
  - 展示 `quick-start-boot-orm-bean-searcher-starter`
  - 展示多表 `join / group by / having` 的原生查询方式

## 运行方式

### 一次启动全部示例

```powershell
cd quick-start-boot-orm\samples
start-all.bat
```

这条命令会同时启动：

- `jpa-sample`
- `mybatis-plus-sample`
- `bean-searcher-sample`

### JPA 示例

```powershell
cd quick-start-boot-orm\samples\jpa-sample
mvn spring-boot:run
```

或直接执行：

```powershell
quick-start-boot-orm\samples\jpa-sample\start.bat
```

### MyBatis Plus 示例

```powershell
cd quick-start-boot-orm\samples\mybatis-plus-sample
mvn spring-boot:run
```

或直接执行：

```powershell
quick-start-boot-orm\samples\mybatis-plus-sample\start.bat
```

### Bean Searcher 示例

```powershell
cd quick-start-boot-orm\samples\bean-searcher-sample
mvn spring-boot:run
```

或直接执行：

```powershell
quick-start-boot-orm\samples\bean-searcher-sample\start.bat
```

## 审计链路说明

三个示例里，审计链路都遵循同一个原则：

1. 业务应用提供 `AuditContextProvider`
2. starter 从 `AuditContextProvider` 获取当前操作者与时间
3. JPA / Mongo / MyBatis Plus 各自使用原生机制把审计值写入实体字段

其中：

- `jpa-sample` 通过 `AuditorAware` 驱动 `@CreatedBy / @CreatedDate / @LastModifiedBy / @LastModifiedDate`
- `mybatis-plus-sample` 通过 `MetaObjectHandler` 自动填充 `createBy / createTime / updateBy / updateTime`
- `bean-searcher-sample` 不负责写模型审计，只演示复杂读查询

## 快速验证命令

### JPA 示例

```powershell
curl http://localhost:8081/orders/bootstrap
curl http://localhost:8081/orders
```

验证点：

- `bootstrap` 返回结果里应包含 `createBy / createTime / updateBy / updateTime`
- `createBy` 和 `updateBy` 的值来自 `SampleAuditConfiguration`

### MyBatis Plus 示例

```powershell
curl http://localhost:8082/tasks/bootstrap
curl http://localhost:8082/tasks
```

验证点：

- `bootstrap` 返回结果里应包含 `createBy / createTime / updateBy / updateTime`
- 说明 starter 已经把 `MetaObjectHandler` 审计填充接入成功

### Bean Searcher 示例

```powershell
curl "http://localhost:8083/reports/orders"
curl "http://localhost:8083/reports/orders?customerName=张&size=10&page=1"
```

验证点：

- 返回结果里应包含 `customerName`
- 返回结果里应包含聚合字段 `totalAmount`
- 带 `customerName=张` 时结果会收敛到张三相关数据

## 推荐验证顺序

如果你第一次验证这个模块，建议顺序如下：

1. 访问 JPA sample 的 `/orders/bootstrap`
2. 再访问 MyBatis Plus sample 的 `/tasks/bootstrap`
3. 最后访问 Bean Searcher sample 的 `/reports/orders`

这样最容易看清：

- JPA 审计是怎么生效的
- MyBatis Plus 审计填充是怎么生效的
- 原生 Bean Searcher 的复杂查询结果长什么样
