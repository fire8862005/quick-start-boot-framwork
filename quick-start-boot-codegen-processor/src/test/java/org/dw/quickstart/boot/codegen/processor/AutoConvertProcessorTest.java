package org.dw.quickstart.boot.codegen.processor;

import static com.google.common.truth.Truth.assertThat;
import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;

import javax.tools.JavaFileObject;

import com.google.testing.compile.Compilation;
import com.google.testing.compile.JavaFileObjects;
import org.junit.jupiter.api.Test;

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
}
