---
title: 场景一：标准 Web 微服务起步
linkTitle: 标准 Web 微服务
description: 组合 core、web、json-starter 与 masking-starter，五分钟搭起统一错误码、全局异常处理与字段脱敏。
weight: 10
icon: fa-solid fa-globe
tags: [快速开始, web, core, json, masking]
categories: [场景快速开始]
---

最常见的新建微服务起步组合：统一对外 JSON 响应协议（`ApiResponse`）、数字错误码（`ErrorCode`）、统一 Jackson 序列化规则，以及响应字段自动脱敏（`@Mask`）。

## 最小可运行示例 {#minimal}

1. ### 引入依赖

   在业务模块 `pom.xml` 中按需加入以下依赖（`quick-start-boot-web` 会自动传递 `quick-start-boot-core` 与 MVC Starter）：

   ```xml {title="pom.xml"}
   <dependencies>
       <dependency>
           <groupId>org.dw</groupId>
           <artifactId>quick-start-boot-web</artifactId>
       </dependency>
       <dependency>
           <groupId>org.dw</groupId>
           <artifactId>quick-start-boot-json-starter</artifactId>
       </dependency>
       <dependency>
           <groupId>org.dw</groupId>
           <artifactId>quick-start-boot-masking-starter</artifactId>
       </dependency>
   </dependencies>
   ```

1. ### 在 `application.yml` 中显式启用 Web 异常处理并统一 JSON 规则

   ```yaml {title="application.yml"}
   quick:
     start:
       boot:
         web:
           exception-handling:
             enabled: true
         json:
           date-format: yyyy-MM-dd HH:mm:ss
           local-date-time-format: yyyy-MM-dd HH:mm:ss
           time-zone: Asia/Shanghai
           write-dates-as-timestamps: false
           safe-number-to-string: true
           fail-on-unknown-properties: false
   ```

1. ### 定义领域错误码枚举

   应用五位业务码推荐按“前两位领域 + 后三位序号”分配，显式写死数字字符串：

   ```java {title="OrderErrorCode.java"}
   import quick.start.boot.core.exception.ErrorCode;

   public enum OrderErrorCode implements ErrorCode {
       ORDER_CLOSED("10001", "订单已关闭");

       private final String code;
       private final String message;

       OrderErrorCode(String code, String message) {
           this.code = code;
           this.message = message;
       }

       @Override
       public String getCode() {
           return code;
       }

       @Override
       public String getMessage() {
           return message;
       }
   }
   ```

1. ### 编写 Controller、脱敏视图与 `JsonOperations` 调用

   ```java {title="UserOrderController.java"}
   import org.springframework.web.bind.annotation.GetMapping;
   import org.springframework.web.bind.annotation.RequestParam;
   import org.springframework.web.bind.annotation.RestController;
   import quick.start.boot.core.exception.BusinessException;
   import quick.start.boot.json.api.JsonOperations;
   import quick.start.boot.masking.api.annotation.Mask;
   import quick.start.boot.masking.core.strategy.EmailMaskingStrategy;
   import quick.start.boot.masking.core.strategy.MobilePhoneMaskingStrategy;
   import quick.start.boot.web.ApiResponse;

   @RestController
   public class UserOrderController {

       private final JsonOperations jsonOperations;

       public UserOrderController(JsonOperations jsonOperations) {
           this.jsonOperations = jsonOperations;
       }

       public record UserView(
               Long id,
               @Mask(strategy = MobilePhoneMaskingStrategy.class) String mobilePhone,
               @Mask(strategy = EmailMaskingStrategy.class) String email) {
       }

       @GetMapping("/api/orders/check")
       public ApiResponse<UserView> check(@RequestParam boolean closed) {
           if (closed) {
               throw new BusinessException(OrderErrorCode.ORDER_CLOSED);
           }
           return ApiResponse.success(new UserView(9007199254740993L, "13800138000", "demo@example.com"));
       }
   }
   ```
{.steps}

## 示例逐段解释 {#explain}

- **正常响应**：`GET /api/orders/check?closed=false` 返回 HTTP 200：
  - `code` 为 `"0"`，`id` 因超出 JS 安全整数自动序列化为字符串，`mobilePhone` 与 `email` 在统一 `ObjectMapper` 序列化时自动脱敏。
- **业务异常响应**：`GET /api/orders/check?closed=true` 依然返回 HTTP 200，响应体为 `{"code":"10001","msg":"订单已关闭","data":null}`。前端必须通过 `code === "0"` 判断业务成功。
- **动态条件脱敏**：需要按当前用户权限决定是否脱敏时，注册一个实现 `MaskingPolicy` 的 Spring Bean，并在注解上指定 `@Mask(strategy = ..., policy = CurrentUserMaskingPolicy.class)`；若策略配置错误，框架会直接抛出异常而**不会降级泄漏明文**。

> [!TIP] 进一步阅读
> - 完整错误码号段与 Filter / Spring Security 接入方式：[异常与数字错误码](/deep-dive/error-and-web/)
> - 为什么不要在业务中自己 `new ObjectMapper()`：[依赖治理与工程规范](/architecture/dependency-governance/#rule-json)
