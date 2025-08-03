package org.dw.mqtt.router;

/**
 * 路由策略类型枚举
 * 提供类型安全的策略选择
 */
public enum RoutingStrategyType {
    
    /**
     * 基于主题前缀的路由策略
     */
    TOPIC_BASED("topic-based", "基于主题前缀的路由策略"),
    
    /**
     * 基于正则表达式的路由策略
     */
    REGEX_BASED("regex-based", "基于正则表达式的路由策略"),
    
    /**
     * 基于消息内容的路由策略
     */
    CONTENT_BASED("content-based", "基于消息内容的路由策略"),
    
    /**
     * 组合路由策略
     */
    COMPOSITE("composite", "组合多种路由策略");
    
    private final String value;
    private final String description;
    
    RoutingStrategyType(String value, String description) {
        this.value = value;
        this.description = description;
    }
    
    public String getValue() {
        return value;
    }
    
    public String getDescription() {
        return description;
    }
    
    /**
     * 根据字符串值获取枚举
     */
    public static RoutingStrategyType fromValue(String value) {
        for (RoutingStrategyType type : values()) {
            if (type.value.equalsIgnoreCase(value)) {
                return type;
            }
        }
        return TOPIC_BASED; // 默认返回主题前缀策略
    }
    
    /**
     * 检查是否为有效的策略类型
     */
    public static boolean isValid(String value) {
        for (RoutingStrategyType type : values()) {
            if (type.value.equalsIgnoreCase(value)) {
                return true;
            }
        }
        return false;
    }
    
    @Override
    public String toString() {
        return value;
    }
} 