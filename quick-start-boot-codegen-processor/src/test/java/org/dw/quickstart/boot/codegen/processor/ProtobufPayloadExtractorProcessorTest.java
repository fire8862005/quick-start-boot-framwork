package org.dw.quickstart.boot.codegen.processor;

import static com.google.common.truth.Truth.assertThat;
import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;

import javax.tools.JavaFileObject;

import com.google.testing.compile.Compilation;
import com.google.testing.compile.JavaFileObjects;
import org.junit.jupiter.api.Test;

class ProtobufPayloadExtractorProcessorTest {

    @Test
    void shouldGeneratePayloadExtractorForProtobufMessageEnvelope() throws Exception {
        Compilation compilation = javac()
                .withProcessors(new ProtobufPayloadExtractorProcessor())
                .compile(protobufPayload(), protobufEnvelope(), marker());

        assertThat(compilation).succeeded();
        String generatedSource = compilation.generatedSourceFile(
                        "example.generated.TestEnvelopePayloadExtractor")
                .orElseThrow()
                .getCharContent(false)
                .toString();
        assertThat(generatedSource).contains("if (envelope.hasHeartbeat())");
        assertThat(generatedSource).contains("return envelope.getHeartbeat();");
        assertThat(generatedSource).contains("if (envelope.hasError())");
        assertThat(generatedSource).contains("return envelope.getError();");
        assertThat(generatedSource).contains("if (envelope.hasSensorData())");
        assertThat(generatedSource).contains("return envelope.getSensorData();");
    }

    @Test
    void shouldFailWhenTargetTypeIsNotProtobufMessage() {
        Compilation compilation = javac()
                .withProcessors(new ProtobufPayloadExtractorProcessor())
                .compile(nonProtobufTarget(), markerForNonProtobufTarget());

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("目标类型必须是 protobuf 生成消息类型");
    }

    @Test
    void shouldFailWhenNoPayloadFieldCanBeExtracted() {
        Compilation compilation = javac()
                .withProcessors(new ProtobufPayloadExtractorProcessor())
                .compile(emptyEnvelope(), markerForEmptyEnvelope());

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("未发现可提取的 oneof payload 字段");
    }

    private JavaFileObject protobufPayload() {
        return JavaFileObjects.forSourceString("example.TestPayload", """
                package example;

                import com.google.protobuf.GeneratedMessageV3;

                public abstract class TestPayload extends GeneratedMessageV3 {
                }
                """);
    }

    private JavaFileObject protobufEnvelope() {
        return JavaFileObjects.forSourceString("example.TestEnvelope", """
                package example;

                import com.google.protobuf.GeneratedMessageV3;

                public abstract class TestEnvelope extends GeneratedMessageV3 {
                    public boolean hasHeartbeat() {
                        return false;
                    }

                    public TestPayload getHeartbeat() {
                        return null;
                    }

                    public boolean hasError() {
                        return false;
                    }

                    public TestPayload getError() {
                        return null;
                    }

                    public boolean hasSensorData() {
                        return false;
                    }

                    public TestPayload getSensorData() {
                        return null;
                    }

                    public String getIgnoredText() {
                        return "";
                    }
                }
                """);
    }

    private JavaFileObject marker() {
        return JavaFileObjects.forSourceString("example.Marker", """
                package example;

                import org.dw.quickstart.boot.codegen.annotation.GenerateProtobufPayloadExtractor;

                @GenerateProtobufPayloadExtractor(TestEnvelope.class)
                public final class Marker {
                }
                """);
    }

    private JavaFileObject nonProtobufTarget() {
        return JavaFileObjects.forSourceString("example.NotProtobuf", """
                package example;

                public final class NotProtobuf {
                }
                """);
    }

    private JavaFileObject markerForNonProtobufTarget() {
        return JavaFileObjects.forSourceString("example.NonProtobufMarker", """
                package example;

                import org.dw.quickstart.boot.codegen.annotation.GenerateProtobufPayloadExtractor;

                @GenerateProtobufPayloadExtractor(NotProtobuf.class)
                public final class NonProtobufMarker {
                }
                """);
    }

    private JavaFileObject emptyEnvelope() {
        return JavaFileObjects.forSourceString("example.EmptyEnvelope", """
                package example;

                import com.google.protobuf.GeneratedMessageV3;

                public abstract class EmptyEnvelope extends GeneratedMessageV3 {
                    public String getName() {
                        return "";
                    }
                }
                """);
    }

    private JavaFileObject markerForEmptyEnvelope() {
        return JavaFileObjects.forSourceString("example.EmptyMarker", """
                package example;

                import org.dw.quickstart.boot.codegen.annotation.GenerateProtobufPayloadExtractor;

                @GenerateProtobufPayloadExtractor(EmptyEnvelope.class)
                public final class EmptyMarker {
                }
                """);
    }
}
