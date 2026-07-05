package org.dw.quickstart.boot.codegen.processor;

import static com.google.common.truth.Truth.assertThat;
import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;

import javax.tools.JavaFileObject;

import com.google.testing.compile.Compilation;
import com.google.testing.compile.JavaFileObjects;
import org.junit.jupiter.api.Test;

class EntityRefProcessorTest {

    @Test
    void shouldGenerateRefConstantsFromReadableProperties() throws Exception {
        Compilation compilation = javac()
                .withProcessors(new EntityRefProcessor())
                .compile(entityType(), entityRefMarker());

        assertThat(compilation).succeeded();
        String generatedSource = compilation.generatedSourceFile("example.generated.UserRef")
                .orElseThrow()
                .getCharContent(false)
                .toString();
        assertThat(generatedSource).contains("public static final String ID = \"id\";");
        assertThat(generatedSource).contains("public static final String USER_NAME = \"userName\";");
        assertThat(generatedSource).contains("public static final String ACTIVE = \"active\";");
        assertThat(generatedSource).doesNotContain("CLASS");
        assertThat(generatedSource).doesNotContain("WRITE_ONLY");
    }

    @Test
    void shouldFailWhenNoReadablePropertyExists() {
        Compilation compilation = javac()
                .withProcessors(new EntityRefProcessor())
                .compile(emptyType(), emptyRefMarker());

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("未发现可生成引用常量的属性");
    }

    private JavaFileObject entityType() {
        return JavaFileObjects.forSourceString("example.User", """
                package example;

                public final class User {
                    public Long getId() {
                        return 1L;
                    }

                    public String getUserName() {
                        return "";
                    }

                    public boolean isActive() {
                        return true;
                    }

                    public void getWriteOnly() {
                    }
                }
                """);
    }

    private JavaFileObject entityRefMarker() {
        return JavaFileObjects.forSourceString("example.RefMarker", """
                package example;

                import org.dw.quickstart.boot.codegen.annotation.EntityRef;

                @EntityRef(User.class)
                public final class RefMarker {
                }
                """);
    }

    private JavaFileObject emptyType() {
        return JavaFileObjects.forSourceString("example.EmptyEntity", """
                package example;

                public final class EmptyEntity {
                }
                """);
    }

    private JavaFileObject emptyRefMarker() {
        return JavaFileObjects.forSourceString("example.EmptyRefMarker", """
                package example;

                import org.dw.quickstart.boot.codegen.annotation.EntityRef;

                @EntityRef(EmptyEntity.class)
                public final class EmptyRefMarker {
                }
                """);
    }
}
