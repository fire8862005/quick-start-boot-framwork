package org.dw.netty.common.constant;

/**
 * 协议名称常量类
 * <p>
 * 提供了框架支持的所有协议的标准命名。
 * 使用常量而非硬编码字符串可以提高代码的可维护性。
 * <p>
 * 注意：实现自定义协议时，建议在此类中添加协议名称常量。
 *
 * @author praying
 * @date 2024/06/25
 */
public class ProtocolNames {

    /**
     * 基于长度字段的JSON协议 (V1版本)
     * <p>
     * 消息格式：[长度字段(4字节)][JSON数据]
     */
    public static final String JSON_V1 = "json-v1";
    
    /**
     * 基于分隔符的字符串协议 (V1版本)
     * <p>
     * 消息格式：[文本数据][行分隔符(\r\n)]
     */
    public static final String STRING_V1 = "string-v1";
    
    /**
     * 基于魔术字节的协议
     * <p>
     * 消息格式：[魔术字节(2字节)][消息类型(1字节)][长度字段(4字节)][数据]
     */
    public static final String MAGIC_BYTE = "magic-byte";
    
    /**
     * HTTP协议
     * <p>
     * 标准HTTP协议，用于处理健康检查请求
     */
    public static final String HTTP = "http";
    
    /**
     * 示例自定义协议
     * <p>
     * 在示例中使用，实际项目中可以替换为具体协议名称
     */
    public static final String CUSTOM = "custom";
    
    /**
     * Protobuf协议
     * <p>
     * 二进制序列化协议，高效且紧凑
     */
    public static final String PROTOBUF = "protobuf";
    
    /**
     * XML协议
     * <p>
     * 可读性强的标记语言协议
     */
    public static final String XML = "xml";
    
    /**
     * 二进制协议
     * <p>
     * 高效的原始二进制数据协议
     */
    public static final String BINARY = "binary";
    
    /**
     * 私有构造函数，防止实例化
     */
    private ProtocolNames() {
        throw new UnsupportedOperationException("Constants class should not be instantiated");
    }
} 