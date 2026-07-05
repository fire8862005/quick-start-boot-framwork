package org.dw.quickstart.boot.codegen.processor;

import java.beans.Introspector;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import javax.annotation.processing.Processor;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.ElementFilter;

import com.google.auto.service.AutoService;
import com.squareup.javapoet.FieldSpec;
import com.squareup.javapoet.JavaFile;
import com.squareup.javapoet.TypeSpec;

import org.dw.quickstart.boot.codegen.annotation.EntityRef;

/**
 * 根据实体可读属性生成字段引用常量类。
 */
@AutoService(Processor.class)
public class EntityRefProcessor extends CodegenProcessorSupport {

    private static final String BOOLEAN_CLASS = "java.lang.Boolean";

    private final Set<String> generatedTypes = new LinkedHashSet<>();

    @Override
    public SourceVersion getSupportedSourceVersion() {
        return SourceVersion.latestSupported();
    }

    @Override
    public Set<String> getSupportedAnnotationTypes() {
        return Set.of(EntityRef.class.getCanonicalName());
    }

    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment roundEnv) {
        if (roundEnv.processingOver()) {
            return false;
        }
        for (Element markerElement : roundEnv.getElementsAnnotatedWith(EntityRef.class)) {
            processMarker(markerElement);
        }
        return true;
    }

    private void processMarker(Element markerElement) {
        if (!isClassOrInterface(markerElement)) {
            printError(markerElement, "@EntityRef 只能标记类或接口");
            return;
        }
        Optional<TypeElement> entityElement = readClassValue(markerElement, EntityRef.class, "value");
        if (entityElement.isEmpty()) {
            printError(markerElement, "未找到 @EntityRef 的 value 类型");
            return;
        }
        Map<String, String> properties = extractReadableProperties(entityElement.get());
        if (properties.isEmpty()) {
            printError(markerElement, "未发现可生成引用常量的属性: " + entityElement.get().getQualifiedName());
            return;
        }
        generateRef(markerElement, entityElement.get(), properties);
    }

    private Map<String, String> extractReadableProperties(TypeElement entityElement) {
        Map<String, String> properties = new LinkedHashMap<>();
        for (ExecutableElement method : ElementFilter.methodsIn(entityElement.getEnclosedElements())) {
            if (!method.getParameters().isEmpty() || method.getModifiers().contains(Modifier.STATIC)
                    || method.getReturnType().getKind() == TypeKind.VOID) {
                continue;
            }
            propertyName(method).ifPresent(property -> properties.putIfAbsent(toConstantName(property), property));
        }
        return properties;
    }

    private Optional<String> propertyName(ExecutableElement method) {
        String methodName = method.getSimpleName().toString();
        if (methodName.startsWith("get") && methodName.length() > 3 && !"getClass".equals(methodName)) {
            return Optional.of(Introspector.decapitalize(methodName.substring(3)));
        }
        if (methodName.startsWith("is") && methodName.length() > 2 && isBoolean(method.getReturnType())) {
            return Optional.of(Introspector.decapitalize(methodName.substring(2)));
        }
        return Optional.empty();
    }

    private boolean isBoolean(TypeMirror typeMirror) {
        return typeMirror.getKind() == TypeKind.BOOLEAN || BOOLEAN_CLASS.equals(typeMirror.toString());
    }

    private String toConstantName(String propertyName) {
        StringBuilder constantName = new StringBuilder();
        for (int index = 0; index < propertyName.length(); index++) {
            char current = propertyName.charAt(index);
            if (Character.isUpperCase(current) && index > 0 && shouldInsertSeparator(propertyName, index)) {
                constantName.append('_');
            }
            constantName.append(Character.toUpperCase(current));
        }
        return constantName.toString();
    }

    private boolean shouldInsertSeparator(String value, int index) {
        char previous = value.charAt(index - 1);
        if (Character.isLowerCase(previous) || Character.isDigit(previous)) {
            return true;
        }
        return index + 1 < value.length() && Character.isLowerCase(value.charAt(index + 1));
    }

    private void generateRef(Element markerElement, TypeElement entityElement, Map<String, String> properties) {
        String refName = entityElement.getSimpleName() + "Ref";
        String generatedTypeName = generatedPackage(entityElement) + "." + refName;
        if (!generatedTypes.add(generatedTypeName)) {
            return;
        }

        TypeSpec.Builder refType = TypeSpec.classBuilder(refName)
                .addModifiers(Modifier.PUBLIC, Modifier.FINAL)
                .addMethod(com.squareup.javapoet.MethodSpec.constructorBuilder()
                        .addModifiers(Modifier.PRIVATE)
                        .build());
        for (Map.Entry<String, String> property : properties.entrySet()) {
            refType.addField(FieldSpec.builder(String.class, property.getKey())
                    .addModifiers(Modifier.PUBLIC, Modifier.STATIC, Modifier.FINAL)
                    .initializer("$S", property.getValue())
                    .build());
        }
        JavaFile javaFile = JavaFile.builder(generatedPackage(entityElement), refType.build())
                .skipJavaLangImports(true)
                .build();
        writeJavaFile(markerElement, javaFile, "生成实体引用常量失败");
    }
}
