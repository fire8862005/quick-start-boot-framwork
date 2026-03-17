# quick-start-boot-json

`quick-start-boot-json` 的准确定位是：**围绕 Jackson 做统一收口的 JSON 基础模块**。

它解决的不是“把 JSON 底层实现彻底抽象掉”，而是把团队里最容易分散、最容易漂移的几件事情集中起来：

- 统一 `ObjectMapper` 行为
- 统一时间格式、时区和大整数序列化策略
- 统一 JSON 操作入口
- 统一异常模型
- 统一多态扩展点

如果接受这个定位，这个模块的职责就会很清晰：

- 业务代码尽量只依赖 `JsonOperations`
- Spring 场景下统一复用自动装配出来的全局 `ObjectMapper`
- 扩展多态时走 `JsonSubtypeRegistrar`
- 不再在业务代码中散落创建新的全局 `ObjectMapper`

## 模块结构

- `quick-start-boot-json`
  用途：聚合模块，只负责组织子模块
- `api`
  对外 `artifactId`：`quick-start-boot-json-api`
  用途：公开 JSON 入口、异常模型、多态扩展 SPI
- `core`
  对外 `artifactId`：`quick-start-boot-json-core`
  用途：默认 JSON 实现、统一 `ObjectMapper` 工厂、通用模块
- `autoconfigure`
  对外 `artifactId`：`quick-start-boot-json-autoconfigure`
  用途：Spring Boot 自动装配与配置绑定
- `starter`
  对外 `artifactId`：`quick-start-boot-json-starter`
  用途：业务应用推荐直接依赖的入口

这里继续采用“内部短目录、外部完整语义”的组织方式，原因是：

- 聚合模块内部路径保持简洁，避免物理目录越来越长
- Maven 坐标仍然保留 `quick-start-boot-json-*` 的完整语义
- 接入方只看依赖坐标和 README 就能理解每个子模块职责

## 最小可运行示例

### 1. 只依赖 starter

业务应用推荐只引入 starter，不需要再单独依赖 `api`、`core` 或 `autoconfigure`。

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-json-starter</artifactId>
    <!-- 示例里直接跟随当前工程版本；实际接入时请替换成你们统一管理的版本 -->
    <version>${project.version}</version>
</dependency>
```

这样依赖的原因是：

- starter 会带上 Jackson 基础依赖和本模块自动装配
- Spring Boot 启动后会自动创建统一的 `ObjectMapper`
- `JsonOperations` 也会一起装配好，业务代码可以直接注入使用

### 2. 在业务代码里统一注入 `JsonOperations`

```java
package demo.json;

import org.springframework.stereotype.Service;

import quick.start.boot.json.api.JsonOperations;

@Service
public class DemoJsonService {

    // 统一注入 JsonOperations，而不是自己 new ObjectMapper，
    // 这样才能稳定复用模块里统一的时间格式、异常包装和大整数策略。
    private final JsonOperations jsonOperations;

    public DemoJsonService(JsonOperations jsonOperations) {
        this.jsonOperations = jsonOperations;
    }

    public String toJson(Object value) {
        // 调用这里时，会自动复用全局 Jackson 配置；
        // 如果序列化失败，抛出的也是模块统一的 JsonSerializeException。
        return jsonOperations.toJson(value);
    }
}
```

### 3. 需要时再补充配置

不是所有属性都必须显式配置。下面这段 YAML 的意义是：把最常调的开关集中列出来，并说明为什么这样配。

```yaml
quick:
  start:
    boot:
      json:
        # 影响 java.util.Date 等传统时间类型的输出格式。
        # 大多数项目都会配，推荐和数据库、日志口径保持一致。
        date-format: yyyy-MM-dd HH:mm:ss

        # 影响 LocalDateTime 的序列化和反序列化格式。
        # 如果不想让 Java Time 和 Date 出现两套格式，通常应与 date-format 保持一致。
        local-date-time-format: yyyy-MM-dd HH:mm:ss

        # 可选项；为空时使用当前 JVM 默认时区。
        # 业务系统跨时区部署时建议显式配置，避免不同机器表现不一致。
        time-zone: Asia/Shanghai

        # 调试时可打开，输出更易读；高频接口默认建议关闭。
        pretty-print: false

        # true 表示把时间写成时间戳；false 表示按 date-format / local-date-time-format 输出。
        # 只要关闭它，前面两个时间格式配置才会真正体现在 JSON 文本里。
        write-dates-as-timestamps: false

        # true 时会把非 ASCII 字符转义成 \\uXXXX；一般场景不常开。
        escape-non-ascii: false

        # 控制哪些字段会参与输出；默认 NON_NULL，表示 null 字段不写出去。
        serialization-inclusion: NON_NULL

        # true 时按属性名字母顺序输出，适合做签名、比对或快照测试。
        sort-properties: false

        # true 时遇到未知字段直接反序列化失败；对外部不稳定输入通常先保持 false。
        fail-on-unknown-properties: false

        # true 时把空字符串按 null 处理，适合兼容老接口或脏数据输入。
        accept-empty-string-as-null: true

        # true 时禁止用数字序号反序列化枚举，可减少“1 到底代表哪个枚举值”的歧义。
        fail-on-numbers-for-enums: false

        # true 时切换到“只看字段”的序列化模式。
        # 这个开关有侵入性，只有 DTO 没有 getter/setter 时才建议开启。
        field-visibility: false

        # true 时把存在前端精度风险的大整数转成字符串。
        # 前后端交互场景通常建议保持开启，也是模块默认值。
        safe-number-to-string: true
```

## 示例逐段解释

### 为什么推荐只依赖 starter

- starter 是业务项目的稳定入口，依赖最清晰
- `api/core/autoconfigure` 更多是给框架内部组合和扩展使用
- 业务项目直接拼这些子模块，后续更容易把自动装配顺序和默认行为拼散

### 为什么推荐统一注入 `JsonOperations`

- `JsonOperations` 对业务暴露的是稳定接口，不要求业务方理解 Jackson 细节
- 统一入口会自动复用模块里的异常包装
- 统一入口和全局 `ObjectMapper` 共享同一套配置，不会出现“Controller 一套规则、工具类另一套规则”

### 一次调用后具体会发生什么

以 `jsonOperations.toJson(value)` 为例，当前链路是：

1. Spring 注入自动装配好的 `JsonOperations`
2. `JsonOperations` 内部复用统一的 `ObjectMapper`
3. `ObjectMapper` 已经提前挂载时间模块、大整数保护模块和多态注册结果
4. 如果序列化失败，会统一包装成 `JsonSerializeException`

也就是说，业务方只看一个调用入口，但底层拿到的是整个模块已经约定好的 JSON 行为。

## 常用属性说明

下面这部分按“用途、常用性、默认或推荐取值、行为、关联项”来写，后续接入时可以直接查。

### `date-format`

用途：控制 `java.util.Date`、`java.sql.Timestamp` 等传统时间类型的文本输出格式。  
常用性：常用，但不是每个项目都必须显式配置。  
默认或推荐：默认 `yyyy-MM-dd HH:mm:ss`；如果你们系统已有统一时间口径，建议保持一致。  
行为：只有 `write-dates-as-timestamps=false` 时，这个格式才会真正体现在输出 JSON 里。  
关联项：通常应和 `local-date-time-format`、`time-zone` 一起看。

### `local-date-time-format`

用途：控制 `LocalDateTime` 的序列化和反序列化格式。  
常用性：常用，建议和 `date-format` 一起确认。  
默认或推荐：默认 `yyyy-MM-dd HH:mm:ss`。  
行为：会同时影响写出和读入；格式不兼容时会直接导致反序列化失败。  
关联项：与 `write-dates-as-timestamps`、`time-zone` 关系最强。

### `time-zone`

用途：控制统一 `ObjectMapper` 使用的时区。  
常用性：跨环境部署时建议显式配置。  
默认或推荐：默认取 JVM 时区；推荐在服务端显式配置，例如 `Asia/Shanghai`。  
行为：为空时跟随当前运行机器；不同机器默认时区不一致时，JSON 时间表现也会跟着漂移。  
关联项：影响 `date-format` 和 `local-date-time-format` 的最终输出语义。

### `pretty-print`

用途：控制是否输出格式化 JSON。  
常用性：调试常用，生产高频链路不常默认开启。  
默认或推荐：默认 `false`，调试接口或人工查看文件时可临时改成 `true`。  
行为：开启后 JSON 更易读，但体积会变大。  
关联项：只影响输出格式，不改变字段值本身。

### `write-dates-as-timestamps`

用途：控制时间类型输出成时间戳还是文本。  
常用性：常用开关。  
默认或推荐：默认 `false`，大多数对外接口推荐保持 `false`。  
行为：`true` 时优先输出时间戳；`false` 时才会使用 `date-format` / `local-date-time-format`。  
关联项：与 `date-format`、`local-date-time-format` 直接相关。

### `escape-non-ascii`

用途：控制非 ASCII 字符是否转义。  
常用性：不算高频。  
默认或推荐：默认 `false`；只有对接特别老旧的协议或日志通道时才考虑开启。  
行为：开启后中文等字符会输出成 `\\uXXXX` 形式，可读性下降，但兼容性更保守。  
关联项：只影响输出表现，不影响对象结构。

### `serialization-inclusion`

用途：控制哪些字段在序列化时参与输出。  
常用性：常用。  
默认或推荐：默认 `NON_NULL`；如果需要保留 null 字段，可改成 `ALWAYS`。  
行为：会直接影响 JSON 中字段的存在与否。  
关联项：与接口契约、前端字段兜底逻辑关系较大。

### `sort-properties`

用途：控制序列化后的字段顺序是否按字母排序。  
常用性：普通接口不算高频，但在签名、回归比对、快照测试里常用。  
默认或推荐：默认 `false`；需要稳定文本输出时再打开。  
行为：开启后输出顺序更稳定，但不是性能优化项。  
关联项：常和 `pretty-print` 一起在调试或测试环境中使用。

### `fail-on-unknown-properties`

用途：控制反序列化时遇到未知字段是否立即失败。  
常用性：常用。  
默认或推荐：默认 `false`；对外部输入不稳定的系统通常先保持关闭。  
行为：开启后更严格，能更早发现契约漂移；关闭后容错更高。  
关联项：和接口版本管理、灰度发布策略关系较大。

### `accept-empty-string-as-null`

用途：控制空字符串能否被当作 null 对象处理。  
常用性：兼容旧系统时常见。  
默认或推荐：默认 `true`，适合兼容脏数据输入。  
行为：开启后反序列化更宽松；关闭后更接近严格校验。  
关联项：和 `fail-on-unknown-properties` 一起决定整体反序列化容错度。

### `fail-on-numbers-for-enums`

用途：控制是否禁止使用数字序号反序列化枚举。  
常用性：中等。  
默认或推荐：默认 `false`；如果你们明确要求接口只能传枚举名称，可考虑打开。  
行为：开启后更严格，能减少“枚举顺序调整导致历史数据错位”的风险。  
关联项：和接口输入规范、前端枚举传值方式直接相关。

### `field-visibility`

用途：切换到“只看字段”的 Jackson 属性发现模式。  
常用性：不算常用，且有一定侵入性。  
默认或推荐：默认 `false`；只有 DTO 没有 getter/setter 或刻意希望绕过访问器时再开启。  
行为：开启后会忽略 Jackson 默认 getter/setter 发现逻辑。  
关联项：对实体、DTO、Lombok、序列化注解位置都有影响，开启前建议评估。

### `safe-number-to-string`

用途：把前端可能丢精度的大整数输出成字符串。  
常用性：前后端分离场景非常常用。  
默认或推荐：默认 `true`，推荐保持开启。  
行为：开启后 `Long`、`BigInteger` 等存在精度风险的值会更保守地输出成字符串。  
关联项：和前端 JavaScript 精度边界、接口字段类型约定关系最强。

## 进阶场景

### 非 Spring 场景下手工创建统一 `ObjectMapper`

如果当前代码不跑在 Spring 容器里，也不建议自己零散配置 `ObjectMapper`。推荐直接复用 `JsonObjectMapperFactory`：

```java
package demo.json;

import java.util.List;

import com.fasterxml.jackson.databind.ObjectMapper;

import quick.start.boot.json.core.support.JsonMapperSettings;
import quick.start.boot.json.core.support.JsonObjectMapperFactory;

public final class DemoManualMapper {

    private DemoManualMapper() {
    }

    public static ObjectMapper create() {
        JsonMapperSettings settings = new JsonMapperSettings();

        // 这里按需覆盖默认值；没改的部分仍然沿用模块统一默认行为。
        settings.setPrettyPrint(true);
        settings.setTimeZone("Asia/Shanghai");

        // 第二个参数可以传多态注册器列表；如果当前场景没有，就传空集合。
        return JsonObjectMapperFactory.createMapper(settings, List.of());
    }
}
```

这个入口的意义是：

- 非 Spring 场景也能拿到和自动装配近似一致的默认规则
- 不用把时间模块、大整数序列化和 feature 开关再手写一遍
- 后续迁回 Spring 场景时，认知模型也更一致

### 通过 `JsonSubtypeRegistrar` 扩展多态子类型

如果你的上层模块有多态消息体系，推荐通过 `JsonSubtypeRegistrar` 显式注册，而不是在任意地方直接拿全局 `ObjectMapper` 调 `registerSubtypes`。

```java
package demo.json;

import java.util.List;

import com.fasterxml.jackson.databind.jsontype.NamedType;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import quick.start.boot.json.api.spi.JsonSubtypeRegistrar;

@Configuration
public class DemoSubtypeConfiguration {

    @Bean
    public JsonSubtypeRegistrar demoMessageSubtypeRegistrar() {
        return () -> List.of(
                // 第一个参数是具体子类型，第二个参数是 Jackson 反序列化时要识别的 type 名称。
                new NamedType(DemoCreateMessage.class, "create"),
                new NamedType(DemoDeleteMessage.class, "delete"));
    }
}
```

这样做的原因是：

- JSON 模块能统一检查多态名称是否重复
- 多个上层模块都注册扩展时，入口更集中、顺序更清晰
- 出现命名冲突时，会在启动期尽早失败，而不是运行时才暴露

## 使用边界

当前模块明确不推荐的做法有：

- 业务代码自己维护另一套全局 `ObjectMapper`
- 在不同子模块里散落各种 `JsonUtils`
- 上层模块绕过 `JsonSubtypeRegistrar` 直接接管统一 mapper 的多态注册

这样做的问题是：

- 容易把统一时间格式和异常模型打散
- 同一个工程里出现多套 JSON 行为，排查问题非常痛苦
- 后续要调整全局策略时，变更面会失控

## 构建与验证

构建整个 JSON 模块族：

```bash
mvn -f quick-start-boot-json/pom.xml test
```

从仓库根目录构建 starter 及其依赖：

```bash
mvn -pl quick-start-boot-json/starter -am test
```
