package org.dw.netty.core.protocol.support;

import org.dw.netty.api.protocol.protobuf.MessageProto;
import org.dw.quickstart.boot.codegen.annotation.GenerateProtobufPayloadExtractor;

@GenerateProtobufPayloadExtractor(MessageProto.MessageEnvelope.class)
public final class EnvelopeMarker {

    // 仅用于触发编译期生成 payload 提取器。

}
