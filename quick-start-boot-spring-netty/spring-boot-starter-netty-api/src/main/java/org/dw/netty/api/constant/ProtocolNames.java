package org.dw.netty.api.constant;

import java.util.Set;

/**
 * 协议名称公开常量。
 */
public final class ProtocolNames {

    public static final String JSON = "json";
    public static final String STRING = "string";
    public static final String MAGIC_BYTE = "magic-byte";
    public static final String HTTP = "http";
    public static final String CUSTOM = "custom";
    public static final String PROTOBUF = "protobuf";
    public static final String XML = "xml";
    public static final String BINARY = "binary";
    public static final String MSGPACK = "msgpack";
    public static final String AVRO = "avro";

    /**
     * 当前正式支持的协议集合。
     */
    public static final Set<String> STABLE_PROTOCOLS = Set.of(
            HTTP,
            STRING,
            JSON,
            PROTOBUF,
            BINARY);

    /**
     * 当前只保留常量、不允许直接运行的预留协议集合。
     */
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
    }
}
