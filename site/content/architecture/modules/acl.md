---
title: quick-start-boot-acl
linkTitle: acl（权限占位与边界）
description: 如实说明 quick-start-boot-acl 当前占位现状，以及现阶段认证权限错误码 2001/2002/2003 的标准协作接入方式。
weight: 160
icon: fa-solid fa-user-shield
tags: [acl, 认证, 权限, ErrorCode]
categories: [单模块架构]
---

> [!WARNING] 当前处于骨架占位阶段
> `quick-start-boot-acl` 目前仅保留 `pom.xml` 坐标占位，**尚未实现登录认证、Token 解析或 RBAC 鉴权过滤链**。请勿假定引入该模块即可自动保护接口。

![quick-start-boot-acl 现状与认证错误协作边界图](/images/arch/arch-acl.svg)
{width="1200" height="560" caption="quick-start-boot-acl 当前占位现状与 core 认证错误模型协作边界（点击图片可全屏放大）"}

## 现阶段标准协作方式 {#current-practice}

- **标准错误模型已就绪（位于 `quick-start-boot-core`）**：
  - `NotAuthenticatedException` → `2001`（请先登录）
  - `LoginExpiredException` → `2002`（登录已失效，请重新登录）
  - `PermissionDeniedException` → `2003`（无权执行该操作）
- **MVC 内抛异常**：在 Controller / Service 中直接抛出上述三类异常，由 `GlobalWebExceptionHandler` 统一输出 HTTP 200 与对应数字码，且固定公开消息不泄漏凭证细节。
- **Filter / Spring Security 链**：由于 `@RestControllerAdvice` 不拦截 Servlet Filter 与安全过滤链，请在 `AuthenticationEntryPoint` 或 `AccessDeniedHandler` 中使用注入的统一 `ObjectMapper` 直接写出 `ApiResponse.failure(CommonErrorCode.LOGIN_EXPIRED)`。

**深入阅读**：[统一异常、数字错误码与 HTTP 边界](/deep-dive/error-and-web/)
