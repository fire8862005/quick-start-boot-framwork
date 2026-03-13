package org.dw.netty.core.protocol.support;

import annotationProcessor.annotation.ProtobufEnvelope;

@ProtobufEnvelope("org.dw.netty.api.protocol.protobuf.MessageProto.MessageEnvelope")
public class EnvelopeMarker {
    // 仅用于标记，不继承（绕过 final 限制）
}