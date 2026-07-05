package org.dw.quickstart.boot.codegen.processor;

import static com.google.common.truth.Truth.assertThat;
import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;

import javax.tools.JavaFileObject;

import com.google.testing.compile.Compilation;
import com.google.testing.compile.JavaFileObjects;
import org.junit.jupiter.api.Test;

class DeepCloneConvertProcessorTest {

    @Test
    void shouldGenerateMapStructDeepCloneMapperForTargetType() throws Exception {
        Compilation compilation = javac()
                .withProcessors(new DeepCloneConvertProcessor())
                .compile(sourceType(), deepCloneMarker());

        assertThat(compilation).succeeded();
        String generatedSource = compilation.generatedSourceFile("example.generated.UserDtoDeepCloneMapper")
                .orElseThrow()
                .getCharContent(false)
                .toString();
        assertThat(generatedSource).contains("@Mapper(");
        assertThat(generatedSource).contains("componentModel = \"spring\"");
        assertThat(generatedSource).contains("mappingControl = DeepClone.class");
        assertThat(generatedSource).contains("UserDto deepClone(UserDto source);");
    }

    @Test
    void shouldFailWhenDeepCloneMarkerIsNotClassOrInterface() {
        Compilation compilation = javac()
                .withProcessors(new DeepCloneConvertProcessor())
                .compile(sourceType(), invalidMarker());

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("@DeepCloneConvert 只能标记类或接口");
    }

    private JavaFileObject sourceType() {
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

    private JavaFileObject deepCloneMarker() {
        return JavaFileObjects.forSourceString("example.DeepCloneMarker", """
                package example;

                import org.dw.quickstart.boot.codegen.annotation.DeepCloneConvert;

                @DeepCloneConvert(UserDto.class)
                public final class DeepCloneMarker {
                }
                """);
    }

    private JavaFileObject invalidMarker() {
        return JavaFileObjects.forSourceString("example.InvalidMarker", """
                package example;

                import org.dw.quickstart.boot.codegen.annotation.DeepCloneConvert;

                @DeepCloneConvert(UserDto.class)
                public enum InvalidMarker {
                    INSTANCE
                }
                """);
    }
}
