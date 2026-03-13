package org.dw.netty.common.constant;

import java.util.Set;

/**
 * 协议名称常量类。
 * <p>
 * 提供框架使用的协议标识常量。
 */
public class ProtocolNames {

    /** JSON 协议。 */
    public static final String JSON = "json";

    /** String 协议。 */
    public static final String STRING = "string";

    /** 预留协议：基于魔术字节的协议。 */
    public static final String MAGIC_BYTE = "magic-byte";

    /** HTTP 协议。 */
    public static final String HTTP = "http";

    /** 预留协议：自定义协议占位常量。 */
    public static final String CUSTOM = "custom";

    /** Protobuf 协议。 */
    public static final String PROTOBUF = "protobuf";

    /** 预留协议：XML 协议。 */
    public static final String XML = "xml";

    /** Binary 协议。 */
    public static final String BINARY = "binary";

    /** 预留协议：MessagePack 协议。 */
    public static final String MSGPACK = "msgpack";

    /** 预留协议：Avro 协议。 */
    public static final String AVRO = "avro";

    /** 当前正式支持的协议集合。 */
    public static final Set<String> STABLE_PROTOCOLS = Set.of(
            HTTP,
            STRING,
            JSON,
            PROTOBUF,
            BINARY);

    /** 当前预留协议集合。 */
    public static final Set<String> RESERVED_PROTOCOLS = Set.of(
            MAGIC_BYTE,
            CUSTOM,
            XML,
            MSGPACK,
            AVRO);

    public static boolean isStableProtocol(String protocolName) {
        return STABLE_PROTOCOLS.contains(protocolName);
    }

    public static boolean isReservedProtocol(String protocolName) {
        return RESERVED_PROTOCOLS.contains(protocolName);
    }

    private ProtocolNames() {
        throw new UnsupportedOperationException("Constants class should not be instantiated");
    }
}
