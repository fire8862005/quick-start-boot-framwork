# quick-start-boot-json

`quick-start-boot-json` 现在采用聚合工程形式，用于统一收口 JSON 基础设施能力。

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

## 推荐依赖方式

业务应用只需要依赖 starter：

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

```java
package demo.json;

import org.springframework.stereotype.Service;

import quick.start.boot.json.api.JsonOperations;

@Service
public class DemoJsonService {

    private final JsonOperations jsonOperations;

    public DemoJsonService(JsonOperations jsonOperations) {
        this.jsonOperations = jsonOperations;
    }

    public String toJson(Object value) {
        return jsonOperations.toJson(value);
    }
}
```

## 配置前缀

统一使用 `quick.start.boot.json`：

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

## 构建方式

构建整个 JSON 模块族：

```bash
mvn -f quick-start-boot-json/pom.xml test
```

从仓库根目录构建 starter 及其依赖：

```bash
mvn -pl quick-start-boot-json/starter -am test
```
