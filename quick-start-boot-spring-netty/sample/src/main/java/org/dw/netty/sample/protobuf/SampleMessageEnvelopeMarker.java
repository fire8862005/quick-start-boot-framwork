package org.dw.netty.sample.protobuf;

import org.dw.netty.api.protocol.protobuf.MessageProto;
import org.dw.quickstart.boot.codegen.annotation.GenerateProtobufPayloadExtractor;

/**
 * Sample 业务侧 protobuf envelope marker 类。
 * <p>
 * 这个类不参与运行时逻辑，只用于在业务模块编译期触发
 * {@link GenerateProtobufPayloadExtractor} 生成 payload 提取器。
 */
@GenerateProtobufPayloadExtractor(MessageProto.MessageEnvelope.class)
final class SampleMessageEnvelopeMarker {

    private SampleMessageEnvelopeMarker() {
    }
}
