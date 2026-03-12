package org.dw.netty.common.constant;

import java.util.Set;

/**
 * 协议名称常量类
 * <p>
 * 提供框架使用的协议标识常量。
 * 使用常量而非硬编码字符串可以提高代码的可维护性。
 * <p>
 * 注意：本类同时包含“正式支持协议”和“预留协议”常量。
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
     * 预留协议：基于魔术字节的协议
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
     * 预留协议：示例自定义协议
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
     * 预留协议：XML协议
     * <p>
     * 可读性强的标记语言协议
     */
    public static final String XML = "xml";
    
    /**
     * 二进制协议
     * <p>
     * 适用场景：嵌入式设备、IoT、低带宽/高频率通信（如传感器上报）
     * <p>
     * 为什么需要：
     * <ul>
     *   <li>Protobuf 虽高效，但仍有元信息开销（tag + wire type）</li>
     *   <li>某些场景只需传输 double 或 int 数组，无需字段名</li>
     *   <li>极致性能要求（如金融行情、工业控制）</li>
     * </ul>
     * <p>
     * 实现建议：
     * <ul>
     *   <li>提供 RawBinaryEncoder / RawBinaryDecoder</li>
     *   <li>支持固定格式（如 [timestamp:8B][value:8B]）</li>
     *   <li>可配合 LengthFieldBasedFrameDecoder 使用</li>
     * </ul>
     */
    public static final String RAW_BINARY = "binary";

    /**
     * 预留协议：MessagePack协议
     * <p>
     * 适用场景：需要比 JSON 更紧凑、比 Protobuf 更灵活的跨语言结构化数据
     * <p>
     * 优势：
     * <ul>
     *   <li>二进制 JSON，体积比 JSON 小 30%～50%</li>
     *   <li>无 schema 约束，动态结构友好</li>
     *   <li>支持所有主流语言（Python/JS/Go/Rust 等生态好）</li>
     * </ul>
     * <p>
     * 与现有协议关系：
     * <ul>
     *   <li>是 JSON 的"二进制升级版"</li>
     *   <li>比 Protobuf 更适合动态数据（如日志、配置变更）</li>
     * </ul>
     * <p>
     * Netty 支持：有成熟库 {@code msgpack-core}
     */
    public static final String MSGPACK = "msgpack";

    /**
     * 预留协议：Avro协议
     * <p>
     * 适用场景：大数据管道（Kafka/Pulsar）、Schema 演化强需求
     * <p>
     * 优势：
     * <ul>
     *   <li>Schema 与数据分离，支持向前/向后兼容</li>
     *   <li>与 Kafka 生态深度集成</li>
     *   <li>压缩率优于 JSON，接近 Protobuf</li>
     * </ul>
     * <p>
     * 何时选 Avro 而非 Protobuf：
     * <ul>
     *   <li>需要频繁修改字段（如增加可选字段）</li>
     *   <li>消费端无法及时更新代码（如第三方系统）</li>
     * </ul>
     * <p>
     * 与 Kafka 或 Flink 集成：用于大数据处理场景
     */
    public static final String AVRO = "avro";

    /**
     * 当前正式支持的协议集合。
     * <p>
     * 只有补齐协议配置器、编解码器和最小测试的协议，才应进入此集合。
     */
    public static final Set<String> STABLE_PROTOCOLS = Set.of(
            HTTP,
            STRING_V1,
            JSON_V1,
            PROTOBUF,
            RAW_BINARY);

    /**
     * 当前仅保留常量声明的预留协议集合。
     * <p>
     * 这些协议尚未形成完整闭环，不能视为正式支持能力。
     */
    public static final Set<String> RESERVED_PROTOCOLS = Set.of(
            MAGIC_BYTE,
            CUSTOM,
            XML,
            MSGPACK,
            AVRO);

    /**
     * 判断是否为当前正式支持协议。
     */
    public static boolean isStableProtocol(String protocolName) {
        return STABLE_PROTOCOLS.contains(protocolName);
    }

    /**
     * 判断是否为当前预留协议。
     */
    public static boolean isReservedProtocol(String protocolName) {
        return RESERVED_PROTOCOLS.contains(protocolName);
    }

    /**
     * 私有构造函数，防止实例化
     */
    private ProtocolNames() {
        throw new UnsupportedOperationException("Constants class should not be instantiated");
    }
}