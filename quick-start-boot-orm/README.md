# quick-start-boot-orm

## 模块定位

`quick-start-boot-orm` 当前定位是：**持久化治理层**。

它负责统一的内容只有这些：

- 审计上下文
- 异常语义描述
- 默认插件
- 默认治理约定
- 接入文档与推荐范式

在使用方式上，框架约定如下：

- 标准事务型业务直接使用原生 `JPA`
- 文档型或聚合型存储直接使用原生 `Mongo`
- SQL 可控、批处理能力强的业务直接使用原生 `MyBatis Plus`
- 多表报表、聚合统计、导出场景直接使用原生 `BeanSearcher`
- 框架通过 starter 把治理能力统一接入这些原生能力

## 快速接入

如果你只想快速判断怎么用，可以直接按下面的最短路径选择：

- 标准关系型业务：引入 `quick-start-boot-orm-jpa-starter`
- 文档型存储：引入 `quick-start-boot-orm-mongo-starter`
- SQL 可控、批量处理或 Wrapper 场景：引入 `quick-start-boot-orm-mybatis-plus-starter`
- 多表报表、join、导出：引入 `quick-start-boot-orm-bean-searcher-starter`

这几个 starter 只负责把治理能力接到原生持久化技术上，不改变你的原生使用方式。

如果你希望直接运行可验证的示例工程，请查看：

- [samples/README.md](/d:/code/java/develop platform/quick-start-boot-framwork/quick-start-boot-orm/samples/README.md)

### 最小治理依赖

如果你的应用只想复用审计上下文和异常描述能力，也可以单独引入治理核心：

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-orm-governance-core</artifactId>
    <version>${project.version}</version>
</dependency>
```

## 模块结构

当前聚合模块拆分为以下 5 个子模块：

- `governance-core`
  - 对外坐标：`quick-start-boot-orm-governance-core`
  - 提供审计上下文与异常描述 SPI
- `jpa-starter`
  - 对外坐标：`quick-start-boot-orm-jpa-starter`
  - 为 JPA 提供审计与错误语义治理
- `mongo-starter`
  - 对外坐标：`quick-start-boot-orm-mongo-starter`
  - 为 Mongo 提供审计与错误语义治理
- `mybatis-plus-starter`
  - 对外坐标：`quick-start-boot-orm-mybatis-plus-starter`
  - 为 MyBatis Plus 提供分页插件、审计填充与错误语义治理
- `bean-searcher-starter`
  - 对外坐标：`quick-start-boot-orm-bean-searcher-starter`
  - 只负责引入原生 `BeanSearcher` 能力，不新增查询包装层

## 治理能力

### 审计上下文

治理核心模块提供：

- `AuditContext`
- `AuditContextProvider`

默认情况下，框架会提供一个 `SYSTEM` 审计上下文。

审计主体默认支持：

- `String`
- `Long`
- `Integer`
- 其他 Spring `ConversionService` 可转换到目标字段类型的值

如果你的业务应用有登录态、租户、链路用户信息等要求，可以覆盖 `AuditContextProvider`：

```java
package demo.orm.governance;

import java.time.Instant;
import java.util.Map;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import quick.start.boot.orm.governance.audit.AuditContext;
import quick.start.boot.orm.governance.audit.AuditContextProvider;

/**
 * 这里演示如何把业务自己的登录态接入审计上下文。
 * starter 内部的 JPA 审计、Mongo 审计、MyBatis Plus 审计填充都会复用这里的返回值。
 */
@Configuration
public class DemoAuditConfiguration {

    @Bean
    public AuditContextProvider auditContextProvider() {
        return () -> new AuditContext(
                "demo-user",
                Instant.now(),
                Map.of("tenantId", "tenant-a"));
    }
}
```

审计值真正落到字段的方式如下：

- `jpa-starter`
  - 通过 `AuditorAware` 把操作者传给 `@CreatedBy / @LastModifiedBy`
  - 通过 Spring Data 审计把时间传给 `@CreatedDate / @LastModifiedDate`
- `mongo-starter`
  - 通过 `AuditorAware` 把操作者传给 Mongo 审计字段
- `mybatis-plus-starter`
  - 通过 `MetaObjectHandler` 自动填充 `createBy / createTime / updateBy / updateTime`

如果你想直接看最终效果：

- JPA 审计效果：`samples/jpa-sample`
- MyBatis Plus 审计效果：`samples/mybatis-plus-sample`

### 异常描述

治理核心模块提供：

- `PersistenceErrorCategory`
- `PersistenceErrorDescriptor`
- `PersistenceErrorDescriptorResolver`
- `CompositePersistenceErrorDescriptorResolver`

这些类型的职责不是替代原生异常，而是帮助应用层把不同持久化技术的异常映射成统一语义。

当前 starter 内置的常见映射包括：

- 冲突类：
  - 唯一索引冲突
  - 约束冲突
  - 乐观锁冲突
- 瞬时类：
  - 死锁
  - 锁等待超时
  - 查询超时
- 不可用类：
  - 数据源不可用
  - 连接层失败
- 查询类：
  - 参数非法
  - 持久化 API 使用错误

例如在全局异常处理里消费：

```java
package demo.orm.governance;

import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import quick.start.boot.orm.governance.error.CompositePersistenceErrorDescriptorResolver;
import quick.start.boot.orm.governance.error.PersistenceErrorDescriptor;

/**
 * 这里不拦截原生 ORM 的使用方式，而是在边界层统一解读异常语义。
 */
@RestControllerAdvice
public class PersistenceExceptionHandler {

    private final CompositePersistenceErrorDescriptorResolver resolver;

    public PersistenceExceptionHandler(CompositePersistenceErrorDescriptorResolver resolver) {
        this.resolver = resolver;
    }

    @ExceptionHandler(Throwable.class)
    public String handle(Throwable throwable) {
        PersistenceErrorDescriptor descriptor = resolver.resolveOrUnknown(throwable);
        return descriptor.errorCode() + ":" + descriptor.message();
    }
}
```

## 适用场景

推荐你按下面的原则选择技术，而不是先考虑统一 API：

- 标准事务型后台：优先 `JPA`
- 文档型数据、聚合存储：优先 `Mongo`
- SQL 可控、Wrapper 丰富、批量处理：优先 `MyBatis Plus`
- 多表、报表、join、group by、having、导出：优先 `Bean Searcher`

## 场景 1：单 Store JPA

### 依赖方式

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-orm-jpa-starter</artifactId>
    <version>${project.version}</version>
</dependency>
```

### 接入步骤

1. 定义 JPA 实体
2. 定义 `JpaRepository`
3. 在业务服务中直接注入 `JpaRepository` 或 `EntityManager`
4. 如果需要自定义审计主体，覆盖 `AuditContextProvider`
5. 如果需要统一错误语义，在边界层注入 `CompositePersistenceErrorDescriptorResolver`

### 最小示例

```java
package demo.orm.jpa;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * 单 Store 场景下，直接写原生 JPA 实体即可。
 * 这里没有任何额外绑定组件，也没有统一网关学习成本。
 */
@Entity
@Table(name = "t_order")
public class OrderEntity {

    @Id
    private Long id;

    private Long customerId;

    private String orderNo;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getCustomerId() {
        return customerId;
    }

    public void setCustomerId(Long customerId) {
        this.customerId = customerId;
    }

    public String getOrderNo() {
        return orderNo;
    }

    public void setOrderNo(String orderNo) {
        this.orderNo = orderNo;
    }
}
```

```java
package demo.orm.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 直接使用 JPA 原生仓储接口，不需要二次包装。
 */
public interface OrderRepository extends JpaRepository<OrderEntity, Long> {
}
```

```java
package demo.orm.jpa;

import java.util.List;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;

/**
 * 通用 CRUD、事务、JPA 专属查询能力都直接使用原生 API。
 */
@Service
public class OrderService {

    private final OrderRepository orderRepository;

    private final EntityManager entityManager;

    public OrderService(OrderRepository orderRepository, EntityManager entityManager) {
        this.orderRepository = orderRepository;
        this.entityManager = entityManager;
    }

    public OrderEntity save(OrderEntity entity) {
        return orderRepository.save(entity);
    }

    public List<OrderEntity> queryByOrderNoPrefix() {
        return entityManager.createQuery(
                        "select o from OrderEntity o where o.orderNo like :prefix",
                        OrderEntity.class)
                .setParameter("prefix", "SO%")
                .getResultList();
    }
}
```

### 优越性

- 零额外抽象
- 保留 `JpaRepository`、`EntityManager`、`Specification` 等完整能力
- 审计与异常语义仍可统一治理

## 场景 2：单 Store MyBatis Plus

### 依赖方式

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-orm-mybatis-plus-starter</artifactId>
    <version>${project.version}</version>
</dependency>
```

### 接入步骤

1. 定义带 `@TableName` 的 PO
2. 定义 `BaseMapper`
3. 在业务服务中直接使用 `BaseMapper`、`LambdaQueryWrapper` 或自定义 SQL
4. 审计字段优先使用以下常用命名：
   - `createBy`
   - `createTime`
   - `updateBy`
   - `updateTime`
5. 如果字段类型不是 `String`，可直接使用数值型字段，starter 会尽量做类型转换

### 最小示例

```java
package demo.orm.mybatisplus;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * 单 Store 场景下直接使用 MyBatis Plus 的 PO。
 */
@TableName("t_sync_task")
public class SyncTaskPo {

    @TableId
    private Long id;

    private String bizType;

    private String status;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getBizType() {
        return bizType;
    }

    public void setBizType(String bizType) {
        this.bizType = bizType;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}
```

```java
package demo.orm.mybatisplus;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;

/**
 * 直接使用 BaseMapper，不再额外包一层统一 CRUD 接口。
 */
public interface SyncTaskMapper extends BaseMapper<SyncTaskPo> {
}
```

```java
package demo.orm.mybatisplus;

import java.util.List;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.springframework.stereotype.Service;

/**
 * 这里展示的是 MyBatis Plus 的原生优势：
 * Wrapper、自定义 SQL、批处理都不受统一网关限制。
 */
@Service
public class SyncTaskService {

    private final SyncTaskMapper syncTaskMapper;

    public SyncTaskService(SyncTaskMapper syncTaskMapper) {
        this.syncTaskMapper = syncTaskMapper;
    }

    public List<SyncTaskPo> findPendingTasks() {
        return syncTaskMapper.selectList(
                Wrappers.<SyncTaskPo>lambdaQuery()
                        .eq(SyncTaskPo::getStatus, "PENDING")
                        .orderByAsc(SyncTaskPo::getId));
    }
}
```

### 优越性

- 保留 `LambdaQueryWrapper`
- 保留批处理与自定义 SQL
- starter 自动补齐分页插件与审计填充

## 场景 3：多 Store 按领域拆分

这个场景的关键不是统一入口，而是按领域边界选择最合适的持久化方式。

- 订单域：JPA
- 设备域：Mongo
- 报表域：Bean Searcher

### 订单域

```java
package demo.multi.order;

import org.springframework.stereotype.Service;

@Service
public class OrderService {

    private final OrderRepository orderRepository;

    public OrderService(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    public OrderEntity save(OrderEntity entity) {
        return orderRepository.save(entity);
    }
}
```

### 设备域

```java
package demo.multi.device;

import java.util.List;

import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

@Service
public class DeviceProfileService {

    private final MongoTemplate mongoTemplate;

    public DeviceProfileService(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    public List<DeviceProfileDocument> findOnlineDevices() {
        Query query = Query.query(Criteria.where("onlineStatus").is("ONLINE"));
        return mongoTemplate.find(query, DeviceProfileDocument.class);
    }
}
```

### 报表域

```java
package demo.multi.report;

import java.util.LinkedHashMap;
import java.util.Map;

import cn.zhxu.bs.BeanSearcher;
import cn.zhxu.bs.SearchResult;
import org.springframework.stereotype.Service;

@Service
public class OrderReportService {

    private final BeanSearcher beanSearcher;

    public OrderReportService(BeanSearcher beanSearcher) {
        this.beanSearcher = beanSearcher;
    }

    public SearchResult<OrderReportRow> page(String customerName) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("customerName-like", customerName);
        params.put("page", 1);
        params.put("size", 20);
        return beanSearcher.search(OrderReportRow.class, params);
    }
}
```

### 优越性

- 多 Store 不需要先发明一个统一 API 再回退
- 每个领域直接使用最适合的原生持久化工具
- 框架统一的是治理，而不是削弱原生能力

### 推荐拆分方式

在同一个应用里，建议按“领域职责”而不是按“技术统一”来拆：

- 订单、库存、结算：JPA
- 设备画像、状态快照、文档聚合：Mongo
- 同步任务、批量加工、复杂 SQL 维护：MyBatis Plus
- 运营报表、联表视图、导出：Bean Searcher

这样拆的好处是：

- 每个领域只学习最合适的原生持久化技术
- 多 Store 并存时不会被统一抽象限制
- 复杂查询不会被错误地塞回事务型 ORM

## 场景 4：原生 Bean Searcher 复杂查询

### 依赖方式

基础查询：

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-orm-bean-searcher-starter</artifactId>
    <version>${project.version}</version>
</dependency>
```

如果需要字段标签：

```xml
<dependency>
    <groupId>cn.zhxu</groupId>
    <artifactId>bean-searcher-label</artifactId>
    <version>${bean-searcher.version}</version>
</dependency>
```

如果需要导出：

```xml
<dependency>
    <groupId>cn.zhxu</groupId>
    <artifactId>bean-searcher-exporter</artifactId>
    <version>${bean-searcher.version}</version>
</dependency>
```

### 多表 join 示例

```java
package demo.orm.report;

import java.math.BigDecimal;

import cn.zhxu.bs.bean.DbField;
import cn.zhxu.bs.bean.SearchBean;

/**
 * 复杂查询直接使用 Bean Searcher 原生能力。
 * 这里演示 tables、where、groupBy、having、orderBy 和字段映射。
 */
@SearchBean(
        tables = """
                t_order o
                left join t_order_item oi on oi.order_id = o.id
                left join t_customer c on c.id = o.customer_id
                """,
        where = "o.deleted = 0",
        groupBy = "o.id, o.order_no, c.customer_name",
        having = "sum(oi.total_amount) > 0",
        orderBy = "o.create_time desc"
)
public class OrderReportRow {

    @DbField("o.id")
    private Long id;

    @DbField("o.order_no")
    private String orderNo;

    @DbField("c.customer_name")
    private String customerName;

    @DbField("sum(oi.total_amount)")
    private BigDecimal totalAmount;

    public Long getId() {
        return id;
    }

    public String getOrderNo() {
        return orderNo;
    }

    public String getCustomerName() {
        return customerName;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }
}
```

```java
package demo.orm.report;

import java.util.LinkedHashMap;
import java.util.Map;

import cn.zhxu.bs.BeanSearcher;
import cn.zhxu.bs.SearchResult;
import org.springframework.stereotype.Service;

/**
 * 原生 BeanSearcher 直接可用，不经过二次查询 DSL 包装。
 */
@Service
public class OrderReportQueryService {

    private final BeanSearcher beanSearcher;

    public OrderReportQueryService(BeanSearcher beanSearcher) {
        this.beanSearcher = beanSearcher;
    }

    public SearchResult<OrderReportRow> page(String customerName, int page, int size) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("customerName-like", customerName);
        params.put("page", page);
        params.put("size", size);
        params.put("sort", "totalAmount");
        params.put("order", "desc");
        return beanSearcher.search(OrderReportRow.class, params);
    }
}
```

### 优越性

- 多表 join、group by、having、聚合字段映射全部直接可用
- 不需要框架再定义一个弱化版读查询接口
- label、exporter、参数过滤器、自定义解析器继续按原生方式使用

### 接入步骤

1. 引入 `quick-start-boot-orm-bean-searcher-starter`
2. 如果需要标签能力，再显式引入 `bean-searcher-label`
3. 如果需要导出能力，再显式引入 `bean-searcher-exporter`
4. 直接定义 `@SearchBean` 读模型
5. 在查询服务中直接注入原生 `BeanSearcher`

## 可复制模板

如果你准备把当前模块用到业务项目里，下面是最推荐的复制方式：

### 模板 A：事务型后台

- 依赖：`quick-start-boot-orm-jpa-starter`
- 写法：`Entity + JpaRepository + Service`
- 治理点：覆盖 `AuditContextProvider`，边界层消费 `CompositePersistenceErrorDescriptorResolver`

### 模板 B：批量作业 / SQL 可控

- 依赖：`quick-start-boot-orm-mybatis-plus-starter`
- 写法：`PO + BaseMapper + Service`
- 治理点：使用默认分页插件与审计填充

### 模板 C：复杂报表 / 联表查询

- 依赖：`quick-start-boot-orm-bean-searcher-starter`
- 写法：`@SearchBean + BeanSearcher`
- 治理点：label/exporter 按需显式追加

## 示例工程

`quick-start-boot-orm/samples` 已提供 3 个可运行样板：

- `jpa-sample`
  - 演示原生 `JpaRepository` 用法
  - 演示 JPA 审计字段自动填充
- `mybatis-plus-sample`
  - 演示原生 `BaseMapper` 与 `LambdaQueryWrapper`
  - 演示 MyBatis Plus 审计字段自动填充
- `bean-searcher-sample`
  - 演示原生 `BeanSearcher`
  - 演示 `join / group by / having / orderBy`
