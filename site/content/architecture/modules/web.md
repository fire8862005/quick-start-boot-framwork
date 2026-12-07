---
title: quick-start-boot-web
linkTitle: web（MVC 统一协议）
description: Spring Boot 3 / Spring MVC 统一响应 ApiResponse 与全局异常分发处理器 GlobalWebExceptionHandler。
weight: 20
icon: fa-solid fa-globe
tags: [web, ApiResponse, 异常处理]
categories: [单模块架构]
---

`quick-start-boot-web` 负责收口 Spring MVC 层的 HTTP 返回协议与异常转换，仅对 Servlet Web 应用生效，且需在 `application.yml` 中显式启用。

![quick-start-boot-web 架构图](/images/arch/arch-web.svg)
{width="1200" height="660" caption="quick-start-boot-web 内部架构（点击图片可全屏放大）"}

## Maven 坐标与最小配置 {#maven}

```xml {title="pom.xml"}
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-web</artifactId>
</dependency>
```

```yaml {title="application.yml"}
quick:
  start:
    boot:
      web:
        exception-handling:
          enabled: true
```

## 关键设计边界 {#boundaries}

- **成功与业务失败均返回 HTTP 200**：通过字符串 `code` 区分（`"0"` 成功，业务码五位 `10000+` 或框架可预期失败 `2001/2002/2003/3001/3002`）。
- **输入校验 vs 返回值校验**：参数约束失败返回 `400 / 5400` 统一提示；方法返回值校验（`RETURN_VALUE`）失败返回 `500 / 5500` 并记录堆栈。
- **Filter / Security 链不经过 Advice**：认证过滤链中须使用注入的统一 `ObjectMapper` 直接写出 `ApiResponse`。
- **可扩展替换**：默认优先级 `Ordered.LOWEST_PRECEDENCE`，声明 `GlobalWebExceptionHandler` 子类 Bean 即可整体替换默认实现。

**深入阅读**：[统一异常与数字错误码](/deep-dive/error-and-web/) · [标准 Web 微服务起步](/quickstart/web-service/)
