# bean-searcher-sample

这个示例展示三件事：

- 业务如何直接注入原生 `BeanSearcher`
- 多表 `join / group by / having / orderBy` 如何通过 `@SearchBean` 声明
- 为什么复杂查询更适合直接使用原生 Bean Searcher

## 运行方式

```powershell
cd quick-start-boot-orm\samples\bean-searcher-sample
mvn spring-boot:run
```

也可以直接执行：

```powershell
start.bat
```

启动后可以访问：

- `GET http://localhost:8083/reports/orders`

这个接口会直接返回联表报表数据。

## 快速验证

查询全部报表：

```powershell
curl "http://localhost:8083/reports/orders"
```

按客户名模糊查询：

```powershell
curl "http://localhost:8083/reports/orders?customerName=张&page=1&size=10"
```

## 查询链路

当前示例的查询链路是：

1. `OrderReportRow` 用 `@SearchBean` 声明 `tables / where / groupBy / having / orderBy`
2. `OrderReportService` 直接注入原生 `BeanSearcher`
3. 控制器把请求参数转换成 Bean Searcher 原生参数
4. 最终结果直接返回联表聚合后的报表行
