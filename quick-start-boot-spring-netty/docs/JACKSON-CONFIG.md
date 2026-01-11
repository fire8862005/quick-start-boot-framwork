# Jackson配置与多态类型处理

## 目录

1. [概述](#概述)
2. [多态类型处理](#多态类型处理)
3. [自动类型注册](#自动类型注册)
4. [配置选项](#配置选项)
5. [最佳实践](#最佳实践)

## 概述

Netty框架集成了Jackson进行JSON序列化和反序列化，特别针对消息的多态类型处理进行了优化。框架通过`@JsonTypeInfo`注解和自动扫描机制，实现了消息类型的自动识别和转换。

## 多态类型处理

### Message接口配置

所有业务消息的基接口`Message`已配置多态类型处理：

```java
@JsonTypeInfo(
    use = Id.NAME,                // 使用逻辑名称作为类型标识符
    include = As.PROPERTY,        // 作为常规属性包含类型信息
    property = "messageType"      // 类型信息的属性名
)
public interface Message {
    String getId();
    long getTimestamp();
}
```

### 类型标识符策略

框架采用`Id.NAME`策略，具有以下特点：

1. **逻辑名称**：使用预定义的逻辑名称而非完整类名
2. **属性包含**：类型信息作为`messageType`属性包含在JSON中
3. **安全性**：避免了使用完整类名可能带来的安全风险

### 使用方式

框架提供两种方式指定消息类型的逻辑名称：

#### 1. 使用@JsonTypeName注解

```java
@JsonTypeName("login")
public class LoginMessage extends AbstractMessage {
    private String username;
    private String password;
    
    // 构造函数、getter和setter
}
```

序列化结果：
```json
{
  "messageType": "login",
  "id": "a7e3c8f9-1b2c-3d4e-5f6a-7b8c9d0e1f2a",
  "timestamp": 1626782400000,
  "username": "user123",
  "password": "secret"
}
```

#### 2. 使用默认类名

当未使用`@JsonTypeName`注解时，框架使用类的简单名称（小写）作为类型标识符：

```java
public class StatusMessage extends AbstractMessage {
    private String code;
    private String description;
    private boolean success;
    
    // 构造函数、getter和setter
}
```

序列化结果：
```json
{
  "messageType": "statusmessage",
  "id": "b8d4e9f0-2c3d-4e5f-6a7b-8c9d0e1f2a3b",
  "timestamp": 1626782400000,
  "code": "200",
  "description": "Success",
  "success": true
}
```

## 自动类型注册

### 自动扫描机制

框架通过`NettyJacksonConfiguration`实现了自动类型注册：

```java
@Bean
public Jackson2ObjectMapperBuilderCustomizer messageTypeCustomizer() {
    return builder -> builder.postConfigurer(mapper -> {
        if (!nettyProperties.getJackson().isEnableMessageSubtypeScan()) {
            log.debug("[messageTypeCustomizer] Message子类型扫描已禁用，跳过处理");
            return;
        }
        
        // 扫描并找出所有Message接口的实现类
        Set<Class<?>> messageSubtypes = findAllTargetClassSubtypes(Message.class);

        if (!messageSubtypes.isEmpty()) {
            log.info("[messageTypeCustomizer] 成功发现Message子类型: 找到{}个实现类", messageSubtypes.size());

            // 创建一个模块来注册所有子类型
            SimpleModule module = new SimpleModule("MessageTypesModule");
            
            // 将每个子类型转换为NamedType并注册
            NamedType[] namedTypes = messageSubtypes.stream()
                .map(cls -> {
                    // 优先使用@JsonTypeName注解
                    JsonTypeName typeName = cls.getAnnotation(JsonTypeName.class);
                    String name;
                    
                    if (typeName != null) {
                        name = typeName.value();
                        log.debug("[messageTypeCustomizer] 注册Message子类: {} 使用@JsonTypeName名称: '{}'", 
                                cls.getName(), name);
                    } else {
                        // 默认使用类名的小写形式
                        name = cls.getSimpleName().toLowerCase();
                        log.debug("[messageTypeCustomizer] 注册Message子类: {} 使用默认名称: '{}'", 
                                cls.getName(), name);
                    }
                    
                    return new NamedType(cls, name);
                })
                .toArray(NamedType[]::new);
            
            // 注册所有子类型
            module.registerSubtypes(namedTypes);
            
            // 将模块添加到ObjectMapper
            mapper.registerModule(module);
            
            log.info("[messageTypeCustomizer] 已注册所有Message子类型到Jackson类型解析器");
        } else {
            log.warn("[messageTypeCustomizer] 未发现Message接口的实现类");
        }
    });
}
```

### 扫描范围配置

通过`netty.message-scan-base-package`属性配置扫描范围：

```yaml
netty:
  jackson:
    # 是否启用Message子类型扫描
    enable-message-subtype-scan: true
    # 扫描基础包路径，多个路径用逗号分隔
    message-scan-base-package: "org.dw.netty,com.yourcompany"
```

### 扫描实现

```java
private Set<Class<?>> findAllTargetClassSubtypes(Class<?> targetClass) {
    String[] basePackages = nettyProperties.getJackson().getMessageScanBasePackage().split(",");
    
    try (ScanResult scanResult = new ClassGraph()
            .acceptPackages(basePackages)
            .enableClassInfo()
            .scan()) {
        
        return scanResult.getClassesImplementing(targetClass.getName())
                .stream()
                .map(ClassInfo::loadClass)
                .filter(cls -> !cls.isInterface() && !Modifier.isAbstract(cls.getModifiers()))
                .collect(Collectors.toSet());
    }
}
```

## 配置选项

### NettyJacksonProperties配置

```java
@Data
@ConfigurationProperties(prefix = "netty.jackson")
public class NettyJacksonProperties {
    
    /**
     * 是否启用Message子类型扫描
     */
    private boolean enableMessageSubtypeScan = true;
    
    /**
     * Message子类型扫描的基础包路径
     */
    private String messageScanBasePackage = "org.dw.netty";
    
    /**
     * 是否启用默认特性
     */
    private boolean enableDefaultFeatures = true;
    
    /**
     * 日期格式模式
     */
    private String dateFormat = "yyyy-MM-dd HH:mm:ss";
    
    /**
     * 时区ID
     */
    private String timeZone = "GMT+8";
    
    /**
     * 是否将日期序列化为时间戳格式
     */
    private boolean writeDatesAsTimestamps = false;
    
    /**
     * 是否启用美化输出（格式化JSON）
     */
    private boolean prettyPrint = false;
}
```

### 配置示例

```yaml
netty:
  jackson:
    # 启用Message子类型扫描
    enable-message-subtype-scan: true
    # 扫描基础包路径
    message-scan-base-package: "org.dw.netty,com.yourcompany.messages"
    # 日期格式
    date-format: "yyyy-MM-dd HH:mm:ss"
    # 时区
    time-zone: "GMT+8"
    # 是否启用默认特性
    enable-default-features: true
```

## 最佳实践

### 1. 消息类型定义

```java
// 推荐：使用@JsonTypeName指定清晰的类型名称
@JsonTypeName("user-login")
public class UserLoginMessage extends AbstractMessage {
    private String userId;
    private String deviceId;
    
    // 构造函数、getter和setter
}

// 如果不使用@JsonTypeName，确保类名清晰
public class SystemNotificationMessage extends AbstractMessage {
    private String content;
    private NotificationType type;
    
    // 构造函数、getter和setter
}
```

### 2. 序列化/反序列化使用

```java
@Service
public class MessageSerializationService {
    
    @Autowired
    private ObjectMapper objectMapper;
    
    public String serialize(Message message) throws JsonProcessingException {
        return objectMapper.writeValueAsString(message);
    }
    
    public Message deserialize(String json) throws JsonProcessingException {
        // Jackson会根据messageType字段自动识别具体类型
        return objectMapper.readValue(json, Message.class);
    }
    
    @SuppressWarnings("unchecked")
    public <T extends Message> T deserialize(String json, Class<T> targetType) 
            throws JsonProcessingException {
        return objectMapper.readValue(json, targetType);
    }
}
```

### 3. 类型安全处理

```java
@Component
public class MessageHandlerService {
    
    public void processMessage(String json) {
        try {
            // 自动反序列化为正确的消息类型
            Message message = objectMapper.readValue(json, Message.class);
            
            // 根据具体类型进行处理
            if (message instanceof UserLoginMessage) {
                handleUserLogin((UserLoginMessage) message);
            } else if (message instanceof SystemNotificationMessage) {
                handleSystemNotification((SystemNotificationMessage) message);
            } else {
                log.warn("未知消息类型: {}", message.getClass().getSimpleName());
            }
        } catch (JsonProcessingException e) {
            log.error("消息反序列化失败", e);
        }
    }
    
    private void handleUserLogin(UserLoginMessage message) {
        // 处理登录消息
    }
    
    private void handleSystemNotification(SystemNotificationMessage message) {
        // 处理系统通知消息
    }
}
```

### 4. 性能优化

- **对象复用**：`ObjectMapper`是线程安全的，可以在Spring容器中作为单例使用
- **模块注册**：一次性注册所有消息类型，避免运行时动态注册
- **类型缓存**：Jackson会缓存类型信息，提高序列化/反序列化性能

### 5. 安全考虑

- **白名单机制**：只注册已知的消息类型，避免反序列化恶意类型
- **类型验证**：在反序列化后验证消息内容的合法性
- **大小限制**：限制单个消息的最大大小，防止内存溢出