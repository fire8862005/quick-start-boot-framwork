---
title: quick-start-boot-masking
linkTitle: masking（数据脱敏）
description: 5 子模块类型安全数据掩码组件：@Mask 注解、14 种内置策略、MaskingPolicy 动态决策与 Fail-Closed 安全边界。
weight: 40
icon: fa-solid fa-mask
tags: [masking, 脱敏, Jackson]
categories: [单模块架构]
---

`quick-start-boot-masking` 提供基于 Java 类型引用的声明式字段脱敏能力，自动向仓库统一 `ObjectMapper` 注册扩展模块，并在配置或执行出错时严格执行 Fail-Closed（绝不降级输出明文）。

![quick-start-boot-masking 架构图](/images/arch/arch-masking.svg)
{width="1200" height="620" caption="quick-start-boot-masking 内部架构（点击图片可全屏放大）"}

## Maven 坐标与使用方式 {#maven}

```xml {title="pom.xml"}
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-masking-starter</artifactId>
</dependency>
```

```java {title="DTO / Record 类型安全声明"}
public record UserView(
        @Mask(strategy = MobilePhoneMaskingStrategy.class) String mobilePhone,
        @Mask(strategy = ChineseNameMaskingStrategy.class, policy = CurrentUserMaskingPolicy.class) String name) {
}
```

## 关键特性与安全边界 {#rules}

- **14 种内置策略**：身份证、手机号、地址、邮箱、银行卡、中文姓名、固话、用户标识、密码、IP、车牌号、首字符保留、空字符串与空值策略。
- **动态上下文决策**：注册自定义 `MaskingPolicy` Spring Bean 读取当前业务上下文决定是否脱敏，启动期冻结索引，核心模块不绑定任何认证框架。
- **Fail-Closed 原则**：属性为 `null` 时保持 `null`；策略或决策器缺失、配置非法或执行异常时直接抛出异常，**绝不降级输出原始明文**。

**深入阅读**：[标准 Web 微服务起步](/quickstart/web-service/)
