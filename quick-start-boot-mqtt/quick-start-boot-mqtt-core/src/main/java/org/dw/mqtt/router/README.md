# MQTT 消息路由系统

## 概述

MQTT消息路由系统提供了灵活的消息路由能力，允许用户根据不同的需求自定义路由策略。系统使用枚举和常量来确保类型安全性和可维护性。

## 特性

- **多种路由策略**: 支持基于主题、正则表达式、消息内容的路由
- **可配置性**: 通过配置文件或代码自定义路由规则
- **组合策略**: 支持多种策略的组合使用
- **扩展性**: 用户可以自定义路由策略
- **容错性**: 提供默认和错误处理器
- **类型安全**: 使用枚举和常量确保配置的正确性

## 路由策略类型

系统提供了以下预定义的路由策略类型：

### 1. 基于主题前缀 (TOPIC_BASED)
```java
RoutingStrategyType.TOPIC_BASED
```

### 2. 基于正则表达式 (REGEX_BASED)
```java
RoutingStrategyType.REGEX_BASED
```

### 3. 基于消息内容 (CONTENT_BASED)
```java
RoutingStrategyType.CONTENT_BASED
```

### 4. 组合策略 (COMPOSITE)
```java
RoutingStrategyType.COMPOSITE
```

## 处理器标记常量

系统提供了以下预定义的处理器标记：

```java
// 基础处理器
HandlerMarkConstants.DEFAULT              // 默认处理器
HandlerMarkConstants.ERROR_HANDLER        // 错误处理器

// 业务处理器
HandlerMarkConstants.DEVICE_MANAGEMENT    // 设备管理
HandlerMarkConstants.SENSOR_DATA          // 传感器数据
HandlerMarkConstants.CONTROL_COMMAND      // 控制指令
HandlerMarkConstants.SYSTEM_MESSAGE       // 系统消息

// 功能处理器
HandlerMarkConstants.ALARM_HANDLER        // 告警处理
HandlerMarkConstants.DATA_HANDLER         // 数据处理
HandlerMarkConstants.URGENT_HANDLER       // 紧急处理
HandlerMarkConstants.LOGGING_HANDLER      // 日志处理
HandlerMarkConstants.VALIDATION_HANDLER   // 验证处理
HandlerMarkConstants.CONVERSION_HANDLER   // 转换处理
HandlerMarkConstants.STORAGE_HANDLER      // 存储处理
HandlerMarkConstants.NOTIFICATION_HANDLER // 通知处理
```

## 配置方式

### 1. 配置文件方式

在 `application.yml` 中配置：

```yaml
spring:
  mqtt:
    router:
      enabled: true
      strategy: topic-based  # 支持: topic-based, regex-based, content-based, composite
      default-handler-mark: DEFAULT
      error-handler-mark: ERROR_HANDLER
      enable-routing-log: true
      strategy-config:
        topic-prefix-mappings:
          - "device/=DEVICE_MANAGEMENT"
          - "sensor/=SENSOR_DATA"
          - "control/=CONTROL_COMMAND"
          - "system/=SYSTEM_MESSAGE"
        regex-mappings:
          - "device/.*/(register|heartbeat)=DEVICE_MANAGEMENT"
          - "sensor/.*/(data|alarm)=SENSOR_DATA"
          - "control/.*/(command|response)=CONTROL_COMMAND"
        content-mappings:
          - '"type":"device"=DEVICE_MANAGEMENT'
          - '"type":"sensor"=SENSOR_DATA'
          - '"type":"control"=CONTROL_COMMAND'
```

### 2. 代码配置方式

#### 使用枚举配置：
```java
@Configuration
public class MQTTConfig {
    
    @Autowired
    private MQTTMessageRouter messageRouter;
    
    @PostConstruct
    public void configureRouter() {
        // 使用枚举设置路由策略
        messageRouter.setRoutingStrategy(MessageRoutingStrategy.topicBasedRouting());
        messageRouter.setDefaultHandlerMark(HandlerMarkConstants.DEFAULT);
        messageRouter.setErrorHandlerMark(HandlerMarkConstants.ERROR_HANDLER);
    }
}
```

#### 使用自定义策略：
```java
@Configuration
public class MQTTConfig {
    
    @Autowired
    private MQTTMessageRouter messageRouter;
    
    @PostConstruct
    public void configureRouter() {
        // 设置自定义路由策略
        MessageRoutingStrategy customStrategy = message -> {
            String topic = message.getTopic();
            if (topic.contains("urgent")) {
                return HandlerMarkConstants.URGENT_HANDLER;
            } else if (topic.startsWith("device/")) {
                return HandlerMarkConstants.DEVICE_MANAGEMENT;
            }
            return HandlerMarkConstants.DEFAULT;
        };
        
        messageRouter.setRoutingStrategy(customStrategy);
    }
}
```

## 路由策略类型

### 1. 基于主题前缀 (topic-based)

根据MQTT主题的前缀进行路由：

```java
MessageRoutingStrategy strategy = MessageRoutingStrategy.topicBasedRouting();
```

### 2. 基于正则表达式 (regex-based)

使用正则表达式匹配主题：

```java
MessageRoutingStrategy strategy = MessageRoutingStrategy.regexBasedRouting();
```

### 3. 基于消息内容 (content-based)

根据消息内容进行路由：

```java
MessageRoutingStrategy strategy = MessageRoutingStrategy.contentBasedRouting();
```

### 4. 组合策略 (composite)

组合多种策略：

```java
MessageRoutingStrategy strategy = MessageRoutingStrategy.compositeRouting(
    MessageRoutingStrategy.topicBasedRouting(),
    MessageRoutingStrategy.contentBasedRouting()
);
```

## 自定义处理器

创建自定义处理器：

```java
@Component
public class CustomHandler implements ChainHandler<MQTTMessage> {
    
    @Override
    public boolean canHandled(MQTTMessage message) {
        return true; // 根据条件决定是否处理
    }
    
    @Override
    public void handler(MQTTMessage message) {
        // 处理消息逻辑
        log.info("Processing message: {}", message.getTopic());
    }
    
    @Override
    public String mark() {
        return HandlerMarkConstants.CUSTOM_HANDLER; // 使用常量
    }
    
    @Override
    public int getOrder() {
        return 100; // 执行顺序
    }
}
```

## 使用示例

### 基本使用

```java
@Service
public class MQTTService {
    
    @Autowired
    private MQTTV3ClientFactory clientFactory;
    
    public void startMQTT() {
        MQTTClient client = clientFactory.getMQTTClient("myClient");
        client.connect();
        client.subscribe("device/+/register");
        client.subscribe("sensor/+/data");
    }
}
```

### 自定义路由策略

```java
@Component
public class CustomRoutingStrategy implements MessageRoutingStrategy {
    
    @Override
    public String routeMessage(MQTTMessage message) {
        String topic = message.getTopic();
        
        // 根据业务逻辑进行路由
        if (topic.contains("alarm")) {
            return HandlerMarkConstants.ALARM_HANDLER;
        } else if (topic.contains("data")) {
            return HandlerMarkConstants.DATA_HANDLER;
        } else if (topic.contains("control")) {
            return HandlerMarkConstants.CONTROL_COMMAND;
        }
        
        return HandlerMarkConstants.DEFAULT;
    }
}
```

### 配置验证

系统会自动验证配置的有效性：

```java
@Configuration
public class MQTTConfig {
    
    @Autowired
    private MQTTMessageRouterProperties properties;
    
    @PostConstruct
    public void validateConfig() {
        if (!properties.isValid()) {
            throw new IllegalStateException("MQTT路由配置无效");
        }
    }
}
```

## 最佳实践

1. **使用常量**: 始终使用 `HandlerMarkConstants` 中定义的常量，避免硬编码字符串
2. **使用枚举**: 使用 `RoutingStrategyType` 枚举来指定路由策略类型
3. **合理设计主题结构**: 使用层次化的主题结构便于路由
4. **选择合适的策略**: 根据业务需求选择最合适的路由策略
5. **提供默认处理器**: 确保所有消息都有对应的处理器
6. **错误处理**: 实现错误处理器处理异常情况
7. **性能考虑**: 避免在路由策略中进行复杂的计算
8. **配置验证**: 使用配置验证器确保配置的正确性

## 扩展点

- 实现 `MessageRoutingStrategy` 接口创建自定义路由策略
- 继承 `ChainHandler` 创建自定义处理器
- 通过配置文件自定义路由规则
- 使用组合策略实现复杂的路由逻辑
- 在 `HandlerMarkConstants` 中添加新的处理器标记常量
- 在 `RoutingStrategyType` 中添加新的策略类型枚举

## 配置验证

系统提供了完整的配置验证功能：

- **策略类型验证**: 确保路由策略类型有效
- **处理器标记验证**: 确保处理器标记有效
- **映射配置验证**: 确保映射配置格式正确
- **自动错误提示**: 提供详细的错误信息和有效值提示 