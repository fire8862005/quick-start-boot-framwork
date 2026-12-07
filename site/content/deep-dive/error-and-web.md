---
title: 统一异常、数字错误码与 HTTP 边界
linkTitle: 异常与数字错误码
description: 详述 ErrorCode 数字号段规则、BusinessException 与技术异常的区分、MVC 分发矩阵及 Filter/Security 接入边界。
weight: 10
icon: fa-solid fa-triangle-exclamation
tags: [core, web, ErrorCode, ApiResponse, 异常处理]
categories: [重点讲解]
---

在多服务协作中，最容易失控的就是错误码混乱（HTTP 状态码与业务码混用、枚举名随重构改变、异常堆栈直接泄漏给前端）。`quick-start-boot-core` 与 `quick-start-boot-web` 通过**数字字符串错误码 + 严格异常分类**收口了这一整条链路。

## 数字错误码号段体系 {#error-code-segments}

`ErrorCode.getCode()` 与 `ApiResponse.code` 始终保持 `String` 类型，前端统一按数字字符串比较（如 `"0"`、`"10001"`），绝不依赖 `msg` 文本或 Java 枚举名称判断业务逻辑。

```echarts {height="300px"}
tooltip:
  trigger: item
  formatter: "{b}：{c} 个容量"
legend:
  bottom: 0
series:
  - name: 框架四位码号段规划
    type: pie
    radius: [40%, 68%]
    itemStyle:
      borderRadius: 6
      borderWidth: 2
    label:
      formatter: "{b}"
    data:
      - { value: 1000, name: "1000-1999 Core 通用" }
      - { value: 1000, name: "2000-2999 认证权限" }
      - { value: 1000, name: "3000-3999 请求控制" }
      - { value: 1000, name: "4000-4999 JSON 技术" }
      - { value: 1000, name: "5000-5999 HTTP 框架" }
      - { value: 4000, name: "6000-9999 组件预留" }
```

| 号段 | 归属 | 已分配数字码与说明 |
| --- | --- | --- |
| `0` | 成功 | 仅限 `ApiResponse.success`；`BaseException` 与 `ApiResponse.failure` 会显式拒绝 `"0"` |
| `1000–1999` | Core 通用错误 | `1001` 业务处理失败、`1002` 参数不正确、`1003` 服务器内部错误 |
| `2000–2999` | 认证与权限 | `2001` 未登录、`2002` 登录失效、`2003` 权限不足 |
| `3000–3999` | 请求控制 | `3001` 限流（`RateLimitExceededException`）、`3002` 重复提交（`DuplicateExecutionException`） |
| `4000–4999` | JSON 技术错误 | `4001` 配置、`4002` 序列化、`4003` 反序列化、`4004` 类型转换 |
| `5000–5999` | HTTP 框架错误 | `5000 + HTTP 状态码`，例如 `5400`、`5404`、`5405`、`5500` |
| `6000–9999` | 框架组件预留 | 新组件接入统一 `ErrorCode` 模型前须先登记子号段 |
| `10000–99999` | 应用业务错误 | 推荐“前两位领域 + 后三位序号”，如订单 `10000–10999`（`10001` 订单已关闭）、库存 `11000–11999` |
{.wide}

> [!WARNING] 不可逆分配铁律
> 固定码必须显式写入枚举字面量，禁止使用 `ordinal()`、`name()` 或哈希生成；已发布错误码严禁改义或复用，废弃后保留占用。

## MVC 异常分发决策流 {#dispatch-flow}

启用 `quick.start.boot.web.exception-handling.enabled=true` 后，`GlobalWebExceptionHandler`（复用 Spring 6 `ResponseEntityExceptionHandler` 分发机制，以 `Ordered.LOWEST_PRECEDENCE` 生效）按下图处理进入 DispatcherServlet 的异常：

```mermaid
flowchart TD
    EX["Controller / Service 抛出异常"] --> Q1{"是否 BusinessException？<br/>(含 2001/2002/2003/3001/3002)"}
    Q1 -- 是 --> R1["HTTP 200<br/>保留业务 code 与公开 msg"]
    Q1 -- 否 --> Q2{"是否其他 BaseException？<br/>(如 JSON 技术异常 400x)"}
    Q2 -- 是 --> R2["HTTP 500<br/>保留技术 code，msg 脱敏为「服务器内部错误」"]
    Q2 -- 否 --> Q3{"是否参数绑定 / 校验异常？<br/>BindException / ConstraintViolation"}
    Q3 -- 是 --> Q4{"是否返回值校验失败？<br/>(路径含 RETURN_VALUE)"}
    Q4 -- 是 --> R3["HTTP 500 / code: 5500<br/>记录服务端堆栈"]
    Q4 -- 否 --> R4["HTTP 400 / code: 5400<br/>统一提示「请求参数不正确」<br/>不回传拒绝值与内部细节"]
    Q3 -- 否 --> Q5{"是否 404/405/413/415 或<br/>@ResponseStatus / ErrorResponse？"}
    Q5 -- 是 --> R5["保留对应 HTTP 状态与协议头(如 Allow)<br/>code: 5000 + status，隐藏内部 reason"]
    Q5 -- 否 --> R6["HTTP 500 / code: 5500<br/>(含 DataAccessException / IllegalArgumentException)<br/>记录堆栈，对外隐藏 SQL 与内部消息"]
```

## 易踩坑的关键边界 {#boundaries}

1. **不要把 `DataAccessException` 一律转为“重复提交”**
   数据库唯一约束冲突只有在业务代码显式捕获并识别场景后，才能转换为领域 `BusinessException`；未知数据库异常默认走 HTTP 500，绝不回传 SQL、表名或连接串。
2. **区分“输入校验”与“返回值校验”**
   `@Validated` AOP 方法校验触发 `ConstraintViolationException` 时，入参非法属于客户端错误（HTTP 400 / `5400`），而方法返回值不满足约束属于服务端缺陷（HTTP 500 / `5500`）。
3. **Filter 与 Spring Security 链不经过 `@RestControllerAdvice`**
   `GlobalWebExceptionHandler` 只覆盖 `DispatcherServlet` 内部。在 Servlet Filter 或 Spring Security `AuthenticationEntryPoint` / `AccessDeniedHandler` 中，请使用注入的统一 `ObjectMapper` 直接写出 `ApiResponse`：

```java {title="Filter 中写出统一登录失效响应"}
response.setStatus(HttpServletResponse.SC_OK);
response.setContentType(MediaType.APPLICATION_JSON_VALUE);
objectMapper.writeValue(
        response.getOutputStream(),
        ApiResponse.failure(CommonErrorCode.LOGIN_EXPIRED));
return; // 终止 filterChain.doFilter
```

4. **遗留类定位区分**
   - `PageResult` 仅作为进程内带 `map` 的转换工具保留（`error` 字段已排除 JSON 序列化防泄漏），新 HTTP 接口统一使用 `ApiResponse`。
   - `ResPayLoad` 属于设备二进制协议应答，不参与 HTTP 返回值统一。

## 配置参数 {#config}

| 属性 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `quick.start.boot.web.exception-handling.enabled` | boolean | `false` | 引入 `quick-start-boot-web` 后显式开启全局异常处理器；如需完整替换可声明 `GlobalWebExceptionHandler` 子类 Bean 使默认 Bean 自动退让 |
{.fields meta="type default"}
