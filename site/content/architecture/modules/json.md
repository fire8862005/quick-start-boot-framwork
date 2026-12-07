---
title: quick-start-boot-json
linkTitle: json（统一 Jackson）
description: 围绕 Jackson 统一收口的 4 子模块聚合族：JsonOperations、统一 ObjectMapper、大整数保护与 JsonSubtypeRegistrar 多态 SPI。
weight: 30
icon: fa-solid fa-code
tags: [json, Jackson, ObjectMapper, SPI]
categories: [单模块架构]
---

`quick-start-boot-json` 的准确定位是**面向 Jackson 的统一封装层**（而非多引擎抽象层），通过 4 个短目录子模块（`api`、`core`、`autoconfigure`、`starter`）彻底消除各业务私自 `new ObjectMapper()` 带来的口径漂移。

![quick-start-boot-json 架构图](/images/arch/arch-json.svg)
{width="1200" height="620" caption="quick-start-boot-json 四子模块架构（点击图片可全屏放大）"}

## 依赖选型与推荐入口 {#maven}

```xml {title="业务应用唯一推荐入口"}
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-json-starter</artifactId>
</dependency>
```

- 纯契约模块仅引 `quick-start-boot-json-api`；底层测试按需引 `quick-start-boot-json-core`；纯 Jackson SPI 扩展（如 `masking-jackson`）直接依赖 Jackson 基础库。

## 常用配置参数（`quick.start.boot.json.*`） {#config}

| 属性 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `date-format` | string | `yyyy-MM-dd HH:mm:ss` | 传统 `Date` / `Timestamp` 输出格式（须 `write-dates-as-timestamps=false`） |
| `local-date-time-format` | string | `yyyy-MM-dd HH:mm:ss` | `LocalDateTime` 序列化与反序列化统一格式 |
| `time-zone` | string | JVM 默认 | 跨时区部署建议显式设为 `Asia/Shanghai` |
| `safe-number-to-string` | boolean | `true` | 超出 JS 安全整数范围的 `Long` / `BigInteger` 自动转字符串 |
| `serialization-inclusion` | enum | `NON_NULL` | 控制是否跳过 `null` 字段输出 |
| `fail-on-unknown-properties` | boolean | `false` | 遇到未知字段是否立即失败 |
| `accept-empty-string-as-null` | boolean | `true` | 兼容老接口将空串按 `null` 反序列化 |
| `fail-on-numbers-for-enums` | boolean | `false` | 禁止按数字序号反序列化枚举，防止顺序变更错位 |
| `sort-properties` / `pretty-print` | boolean | `false` | 签名比对或调试场景按需开启 |
{.fields meta="type default"}

## 进阶用法：非 Spring 工厂与多态注册 SPI {#advanced}

```java {tab="JsonSubtypeRegistrar 多态注册" group="json-adv" value="spi"}
@Configuration
public class DemoSubtypeConfiguration {
    @Bean
    public JsonSubtypeRegistrar demoMessageSubtypeRegistrar() {
        return () -> List.of(
                new NamedType(DemoCreateMessage.class, "create"),
                new NamedType(DemoDeleteMessage.class, "delete"));
    }
}
```

```java {tab="非 Spring 场景手工构造 Mapper" value="manual"}
JsonMapperSettings settings = new JsonMapperSettings();
settings.setPrettyPrint(true);
settings.setTimeZone("Asia/Shanghai");
ObjectMapper mapper = JsonObjectMapperFactory.createMapper(settings, List.of());
```

## 构建与验证 {#verify}

```bash {title="运行 JSON 模块族测试"}
mvn -f quick-start-boot-json/pom.xml test
# 或从仓库根目录构建 starter 及其依赖
mvn -pl quick-start-boot-json/starter -am test
```
