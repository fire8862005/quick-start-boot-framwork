package org.dw.quickstart.boot.codegen.processor;

import static com.google.common.truth.Truth.assertThat;
import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;

import javax.tools.JavaFileObject;

import com.google.testing.compile.Compilation;
import com.google.testing.compile.JavaFileObjects;
import org.junit.jupiter.api.Test;
import org.mapstruct.ap.MappingProcessor;

class AutoConvertProcessorTest {

    @Test
    void shouldGenerateMapStructMapperForSourceAndTargetTypes() throws Exception {
        Compilation compilation = javac()
                .withProcessors(new AutoConvertProcessor())
                .compile(sourceDto(), targetDo(), autoConvertMarker());

        assertThat(compilation).succeeded();
        String generatedSource = compilation.generatedSourceFile("example.generated.UserDtoMapper")
                .orElseThrow()
                .getCharContent(false)
                .toString();
        assertThat(generatedSource).contains("@Mapper(");
        assertThat(generatedSource).contains("componentModel = \"spring\"");
        assertThat(generatedSource).contains("unmappedTargetPolicy = ReportingPolicy.ERROR");
        assertThat(generatedSource).contains("UserDo convertToUserDo(UserDto source);");
    }

    @Test
    void shouldFailWhenAutoConvertMarkerIsNotClassOrInterface() {
        Compilation compilation = javac()
                .withProcessors(new AutoConvertProcessor())
                .compile(sourceDto(), targetDo(), invalidMarker());

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("@AutoConvert 只能标记类或接口");
    }

    @Test
    void shouldGenerateMapperForGenericSourceAndTargetTypes() throws Exception {
        Compilation compilation = javac()
                .withProcessors(new AutoConvertProcessor(), new MappingProcessor())
                .compile(genericSource(), genericTarget(), genericAutoConvertMarker());

        assertThat(compilation).succeeded();
        String generatedSource = compilation.generatedSourceFile("example.generated.SourceEnvelopeMapper")
                .orElseThrow()
                .getCharContent(false)
                .toString();
        assertThat(generatedSource).contains("public interface SourceEnvelopeMapper");
        assertThat(generatedSource).contains("TargetEnvelope convertToTargetEnvelope(SourceEnvelope source);");
    }

    private JavaFileObject sourceDto() {
        return JavaFileObjects.forSourceString("example.UserDto", """
                package example;

                public final class UserDto {
                    private String name;

                    public String getName() {
                        return name;
                    }
                }
                """);
    }

    private JavaFileObject targetDo() {
        return JavaFileObjects.forSourceString("example.UserDo", """
                package example;

                public final class UserDo {
                    private String name;

                    public String getName() {
                        return name;
                    }
                }
                """);
    }

    private JavaFileObject autoConvertMarker() {
        return JavaFileObjects.forSourceString("example.MapperMarker", """
                package example;

                import org.dw.quickstart.boot.codegen.annotation.AutoConvert;

                @AutoConvert(source = UserDto.class, target = UserDo.class)
                public final class MapperMarker {
                }
                """);
    }

    private JavaFileObject invalidMarker() {
        return JavaFileObjects.forSourceString("example.InvalidMarker", """
                package example;

                import org.dw.quickstart.boot.codegen.annotation.AutoConvert;

                @AutoConvert(source = UserDto.class, target = UserDo.class)
                public enum InvalidMarker {
                    INSTANCE
                }
                """);
    }

    private JavaFileObject genericSource() {
        return JavaFileObjects.forSourceString("example.SourceEnvelope", """
                package example;

                public final class SourceEnvelope<T> {
                    private T payload;

                    public T getPayload() {
                        return payload;
                    }

                    public void setPayload(T payload) {
                        this.payload = payload;
                    }
                }
                """);
    }

    private JavaFileObject genericTarget() {
        return JavaFileObjects.forSourceString("example.TargetEnvelope", """
                package example;

                public final class TargetEnvelope<T> {
                    private T payload;

                    public T getPayload() {
                        return payload;
                    }

                    public void setPayload(T payload) {
                        this.payload = payload;
                    }
                }
                """);
    }

    private JavaFileObject genericAutoConvertMarker() {
        return JavaFileObjects.forSourceString("example.GenericMapperMarker", """
                package example;

                import org.dw.quickstart.boot.codegen.annotation.AutoConvert;

                @AutoConvert(source = SourceEnvelope.class, target = TargetEnvelope.class)
                public final class GenericMapperMarker {
                }
                """);
    }

}
