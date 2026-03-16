# quick-start-boot-json

`quick-start-boot-json` 当前的准确定位是：**Jackson 统一封装层**。

它不是“底层实现可随时替换且应用层完全无感”的 JSON 抽象层，而是围绕 Jackson 做统一收口：

- 统一 `ObjectMapper` 行为
- 统一时间格式和大整数序列化规则
- 统一 JSON 操作入口
- 统一异常模型
- 统一多态扩展点

如果接受这个定位，当前模块结构和依赖方式就会比较稳定，也更符合仓库现状。

## 模块结构

- `quick-start-boot-json`：聚合模块，只负责组织子模块
- `api` 目录
  - 对外 `artifactId`：`quick-start-boot-json-api`
  - 公开 JSON 入口、异常模型、多态扩展 SPI
- `core` 目录
  - 对外 `artifactId`：`quick-start-boot-json-core`
  - 默认 JSON 实现、统一 `ObjectMapper` 工厂、通用模块
- `autoconfigure` 目录
  - 对外 `artifactId`：`quick-start-boot-json-autoconfigure`
  - Spring Boot 自动装配与配置绑定
- `starter` 目录
  - 对外 `artifactId`：`quick-start-boot-json-starter`
  - 对外 starter 入口

这里采用“内部短目录、外部完整语义”的原因是：

- 聚合模块内部优先保持物理路径简洁，避免目录重复和层级过深
- Maven 坐标和文档名称继续保持 `quick-start-boot-json-*` 的完整语义
- 接入方看依赖坐标就能理解模块职责，不需要去猜 `api/core/starter` 的具体含义

## 推荐依赖方式

业务应用只需要依赖 starter：

- 这一个依赖会同时带上 Jackson 基础依赖和本模块的自动装配
- 业务应用不需要再单独依赖 `api/core/autoconfigure`
- 如果应用已经是 Spring Boot 项目，这就是推荐入口

```xml
<dependency>
    <groupId>org.dw</groupId>
    <artifactId>quick-start-boot-json-starter</artifactId>
    <version>${project.version}</version>
</dependency>
```

不建议业务应用直接依赖：

- `quick-start-boot-json-api`
- `quick-start-boot-json-core`
- `quick-start-boot-json-autoconfigure`

这些子模块主要用于框架内部组合与扩展。

## 推荐使用方式

- Spring 场景统一注入 `JsonOperations`
- 需要底层 mapper 时统一注入全局 `ObjectMapper`
- 不再使用旧的 `JsonUtils`
- 不再在业务代码中散落创建全局 `ObjectMapper`

下面这个示例为什么推荐这样写：

- `JsonOperations` 是对业务开放的统一接口，业务代码不需要直接依赖 Jackson 配置细节
- 注入方式由 Spring 管理，可以自然复用全局同一个 `ObjectMapper`
- 业务方法执行后，会自动继承模块统一配置，例如时间格式、安全 Long 序列化、多态扩展等规则

```java
package demo.json;

import org.springframework.stereotype.Service;

import quick.start.boot.json.api.JsonOperations;

@Service
public class DemoJsonService {

    // 通过统一入口复用全局 Jackson 规则
    private final JsonOperations jsonOperations;

    public DemoJsonService(JsonOperations jsonOperations) {
        this.jsonOperations = jsonOperations;
    }

    // 调用后会返回按全局统一规则序列化后的 JSON 字符串
    public String toJson(Object value) {
        return jsonOperations.toJson(value);
    }
}
```

## 配置前缀

统一使用 `quick.start.boot.json`：

关键参数建议按下面方式理解：

- `date-format`
  - 影响 `Date` 类型输出格式
- `local-date-time-format`
  - 影响 `LocalDateTime` 输出格式
- `pretty-print`
  - 是否输出格式化 JSON，适合调试，不建议默认在高频生产链路打开
- `fail-on-unknown-properties`
  - 反序列化时遇到未知字段是否直接报错
- `safe-number-to-string`
  - 是否把超出 JavaScript 安全范围的数值转成字符串，前后端交互场景通常建议开启

```yaml
quick:
  start:
    boot:
      json:
        date-format: yyyy-MM-dd HH:mm:ss
        local-date-time-format: yyyy-MM-dd HH:mm:ss
        pretty-print: false
        write-dates-as-timestamps: false
        fail-on-unknown-properties: false
        field-visibility: false
        safe-number-to-string: true
```

## 扩展方式

- 需要注册 JSON 多态子类型时，声明 `JsonSubtypeRegistrar` Bean
- 上层模块不应自行接管全局 `ObjectMapper`
- 其他框架模块如 `spring-boot-starter-netty`，通过公开扩展点接入自身的多态子类型注册

这意味着：

- 上层模块如果有自己的消息体系，可以通过扩展点补充 Jackson 的多态注册
- 但不应该再重新声明另一套全局 `ObjectMapper`
- 否则就会破坏“统一封装层”的目标

## 构建方式

构建整个 JSON 模块族：

```bash
mvn -f quick-start-boot-json/pom.xml test
```

从仓库根目录构建 starter 及其依赖：

```bash
mvn -pl quick-start-boot-json/starter -am test
```
