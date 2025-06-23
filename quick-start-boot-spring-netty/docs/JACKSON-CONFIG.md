# Jackson 配置指南

本文档详细介绍了Netty框架中Jackson序列化/反序列化的配置选项。系统提供了高度可配置的Jackson设置，允许您根据需求定制JSON处理行为。

## 配置属性概览

所有Jackson相关配置都位于`netty.jackson`命名空间下。您可以在`application.yml`或`application.properties`文件中进行配置。

## 基础配置示例

```yaml
netty:
  jackson:
    # 类型处理配置
    enable-default-typing: true  # 是否为非final类启用默认类型处理
    type-property-name: "@type"  # 类型信息属性名
    use-class-name-id-resolver: false  # 类型ID解析方式: true=类名, false=名称
    
    # 格式化配置
    pretty-print: true  # 格式化输出(开发环境推荐)
    date-format: "yyyy-MM-dd'T'HH:mm:ss.SSSZ"  # 日期格式
    time-zone: "Asia/Shanghai"  # 时区设置
    
    # 安全配置
    base-package-prefix: "com.example"  # 允许多态处理的基础包
    allowed-subtypes:  # 额外允许的子包列表
      - "org.dw.netty.message"
      - "com.thirdparty.model"
```

## 详细配置选项

### 多态类型处理

这些选项控制如何在JSON中包含和处理类型信息：

| 属性                      | 类型      | 默认值    | 描述                                  |
|-------------------------|---------|--------|-------------------------------------|
| enable-default-typing   | boolean | false  | 是否为非final类启用默认类型处理                 |
| type-property-name      | String  | @class | 类型信息属性名                             |
| use-class-name-id-resolver | boolean | true   | true=使用类名作为类型ID, false=使用名称        |
| base-package-prefix     | String  | org.dw.netty | 允许多态处理的基础包前缀(安全限制)          |
| allowed-subtypes        | List    | []     | 额外允许进行多态类型处理的包列表                    |

### 格式化选项

这些选项控制JSON输出的格式：

| 属性                      | 类型      | 默认值             | 描述                               |
|-------------------------|---------|-----------------|----------------------------------|
| pretty-print            | boolean | false           | 是否格式化JSON输出(美化)                 |
| date-format             | String  | yyyy-MM-dd HH:mm:ss | 日期格式模式                      |
| time-zone               | String  | (系统默认)          | 时区ID                             |
| write-dates-as-timestamps | boolean | false           | 是否将日期写为时间戳                      |
| escape-non-ascii        | boolean | false           | 是否转义非ASCII字符                    |
| serialization-inclusion  | String  | NON_NULL        | 序列化包含策略(ALWAYS/NON_NULL等)      |
| sort-properties         | boolean | false           | 是否按字母顺序排序属性                     |

### 反序列化选项

这些选项控制如何处理JSON到对象的转换：

| 属性                       | 类型      | 默认值   | 描述                           |
|--------------------------|---------|-------|------------------------------|
| fail-on-unknown-properties | boolean | false | 是否在遇到未知属性时失败               |
| accept-empty-string-as-null | boolean | true  | 是否将空字符串作为null对象            |
| fail-on-numbers-for-enums  | boolean | false | 是否在枚举值为数字时失败               |

### 其他选项

| 属性                       | 类型      | 默认值   | 描述                           |
|--------------------------|---------|-------|------------------------------|
| enable-default-features   | boolean | true  | 是否启用ObjectMapper自动发现注解     |
| field-visibility          | boolean | true  | true=字段优先, false=方法优先      |
| enable-message-subtype-scan | boolean | true  | 是否启用Message子类型扫描          |

## 环境特定配置

框架会自动检测当前运行环境，并应用特定的优化：

- **开发环境** (`spring.profiles.active=dev` 或 `development`)
  - 自动启用格式化输出(prettyPrint)
  - 更详细的日志记录

- **生产环境** (`spring.profiles.active=prod` 或 `production`)
  - 禁用格式化输出以提高性能
  - 更严格的安全设置

## 与Message接口的集成

系统会自动扫描并注册实现`Message`接口的类，以支持多态序列化/反序列化。

如果Message类上已有`@JsonTypeInfo`注解，则优先使用注解定义的类型处理方式，不受全局设置影响。

### 指定消息扫描包

可以通过以下配置指定额外的消息扫描包：

```yaml
netty:
  message-scan-base-package: "com.example.messages"
```

## 最佳实践

1. **开发环境配置**

```yaml
netty:
  jackson:
    pretty-print: true
    enable-default-typing: true
```

2. **生产环境配置**

```yaml
netty:
  jackson:
    pretty-print: false  # 禁用美化提高性能
    serialization-inclusion: "NON_NULL"  # 减小JSON体积
    enable-default-typing: false  # 仅对标注了@JsonTypeInfo的类使用类型信息
```

3. **最安全配置**

```yaml
netty:
  jackson:
    enable-default-typing: false
    base-package-prefix: "com.yourcompany"
    allowed-subtypes:
      - "com.yourcompany.model"
``` 