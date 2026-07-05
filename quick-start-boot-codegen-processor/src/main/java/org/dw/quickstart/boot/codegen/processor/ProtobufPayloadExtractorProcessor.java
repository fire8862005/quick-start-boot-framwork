package org.dw.quickstart.boot.codegen.processor;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.Filer;
import javax.annotation.processing.Messager;
import javax.annotation.processing.Processor;
import javax.annotation.processing.ProcessingEnvironment;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.AnnotationValue;
import javax.lang.model.element.Element;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.ElementFilter;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import javax.tools.Diagnostic;

import com.google.auto.service.AutoService;
import com.squareup.javapoet.ClassName;
import com.squareup.javapoet.JavaFile;
import com.squareup.javapoet.MethodSpec;
import com.squareup.javapoet.TypeName;
import com.squareup.javapoet.TypeSpec;

import org.dw.quickstart.boot.codegen.annotation.GenerateProtobufPayloadExtractor;

/**
 * 根据 protobuf envelope 类型生成 payload 提取器。
 * <p>
 * 处理器只分析编译期类型模型，不加载正在编译的业务类，避免注解处理阶段出现类加载顺序问题。
 */
@AutoService(Processor.class)
public class ProtobufPayloadExtractorProcessor extends AbstractProcessor {

    private static final String GENERATED_MESSAGE_V3 = "com.google.protobuf.GeneratedMessageV3";

    private Types types;
    private Elements elements;
    private Filer filer;
    private Messager messager;
    private TypeMirror protobufMessageType;
    private final Set<String> generatedTypes = new LinkedHashSet<>();

    @Override
    public synchronized void init(ProcessingEnvironment processingEnv) {
        super.init(processingEnv);
        this.types = processingEnv.getTypeUtils();
        this.elements = processingEnv.getElementUtils();
        this.filer = processingEnv.getFiler();
        this.messager = processingEnv.getMessager();
        TypeElement protobufMessageElement = elements.getTypeElement(GENERATED_MESSAGE_V3);
        if (protobufMessageElement != null) {
            this.protobufMessageType = protobufMessageElement.asType();
        }
    }

    @Override
    public SourceVersion getSupportedSourceVersion() {
        return SourceVersion.latestSupported();
    }

    @Override
    public Set<String> getSupportedAnnotationTypes() {
        return Set.of(GenerateProtobufPayloadExtractor.class.getCanonicalName());
    }

    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment roundEnv) {
        if (roundEnv.processingOver()) {
            return false;
        }
        for (Element markerElement : roundEnv.getElementsAnnotatedWith(GenerateProtobufPayloadExtractor.class)) {
            processMarker(markerElement);
        }
        return true;
    }

    private void processMarker(Element markerElement) {
        Optional<TypeElement> envelopeElement = readEnvelopeElement(markerElement);
        if (envelopeElement.isEmpty()) {
            printError(markerElement, "未找到 @GenerateProtobufPayloadExtractor 的 value 类型");
            return;
        }
        TypeElement envelope = envelopeElement.get();
        if (!isProtobufMessage(envelope.asType())) {
            printError(markerElement, "目标类型必须是 protobuf 生成消息类型: " + envelope.getQualifiedName());
            return;
        }

        List<PayloadField> payloadFields = extractPayloadFields(envelope);
        if (payloadFields.isEmpty()) {
            printError(markerElement, "未发现可提取的 oneof payload 字段: " + envelope.getQualifiedName());
            return;
        }
        generateExtractor(markerElement, envelope, payloadFields);
    }

    private Optional<TypeElement> readEnvelopeElement(Element markerElement) {
        for (AnnotationMirror annotationMirror : markerElement.getAnnotationMirrors()) {
            if (!GenerateProtobufPayloadExtractor.class.getCanonicalName()
                    .equals(annotationMirror.getAnnotationType().toString())) {
                continue;
            }
            for (Map.Entry<? extends ExecutableElement, ? extends AnnotationValue> entry
                    : annotationMirror.getElementValues().entrySet()) {
                if (!entry.getKey().getSimpleName().contentEquals("value")) {
                    continue;
                }
                Object value = entry.getValue().getValue();
                if (value instanceof TypeMirror typeMirror) {
                    Element typeElement = types.asElement(typeMirror);
                    if (typeElement instanceof TypeElement envelopeElement) {
                        return Optional.of(envelopeElement);
                    }
                }
            }
        }
        return Optional.empty();
    }

    private List<PayloadField> extractPayloadFields(TypeElement envelopeElement) {
        Map<String, ExecutableElement> getters = new LinkedHashMap<>();
        List<String> hasMethodOrder = new ArrayList<>();

        for (ExecutableElement method : ElementFilter.methodsIn(envelopeElement.getEnclosedElements())) {
            if (!method.getParameters().isEmpty()) {
                continue;
            }
            String methodName = method.getSimpleName().toString();
            if (isPayloadPresenceMethod(method)) {
                hasMethodOrder.add(methodName.substring(3));
                continue;
            }
            if (methodName.startsWith("get") && methodName.length() > 3 && isProtobufMessage(method.getReturnType())) {
                getters.put(methodName.substring(3), method);
            }
        }

        List<PayloadField> fields = new ArrayList<>();
        for (String fieldName : hasMethodOrder) {
            ExecutableElement getter = getters.get(fieldName);
            if (getter != null) {
                fields.add(new PayloadField("has" + fieldName, getter.getSimpleName().toString()));
            }
        }
        return fields;
    }

    private boolean isPayloadPresenceMethod(ExecutableElement method) {
        String methodName = method.getSimpleName().toString();
        return methodName.startsWith("has")
                && methodName.length() > 3
                && method.getReturnType().getKind() == TypeKind.BOOLEAN;
    }

    private boolean isProtobufMessage(TypeMirror typeMirror) {
        return protobufMessageType != null && types.isAssignable(typeMirror, protobufMessageType);
    }

    private void generateExtractor(Element markerElement, TypeElement envelopeElement, List<PayloadField> payloadFields) {
        String envelopePackage = elements.getPackageOf(envelopeElement).getQualifiedName().toString();
        String generatedPackage = envelopePackage + ".generated";
        String extractorName = envelopeElement.getSimpleName() + "PayloadExtractor";
        String generatedTypeName = generatedPackage + "." + extractorName;
        if (!generatedTypes.add(generatedTypeName)) {
            return;
        }

        ClassName generatedMessageClass = ClassName.get("com.google.protobuf", "GeneratedMessageV3");
        MethodSpec.Builder extractMethod = MethodSpec.methodBuilder("extract")
                .addModifiers(Modifier.PUBLIC, Modifier.STATIC)
                .returns(generatedMessageClass)
                .addParameter(TypeName.get(envelopeElement.asType()), "envelope");
        for (PayloadField payloadField : payloadFields) {
            extractMethod.beginControlFlow("if (envelope.$L())", payloadField.hasMethodName())
                    .addStatement("return envelope.$L()", payloadField.getterMethodName())
                    .endControlFlow();
        }
        extractMethod.addStatement("return null");

        TypeSpec extractorType = TypeSpec.classBuilder(extractorName)
                .addModifiers(Modifier.PUBLIC, Modifier.FINAL)
                .addMethod(MethodSpec.constructorBuilder()
                        .addModifiers(Modifier.PRIVATE)
                        .build())
                .addMethod(extractMethod.build())
                .build();

        JavaFile javaFile = JavaFile.builder(generatedPackage, extractorType)
                .skipJavaLangImports(true)
                .build();
        try {
            javaFile.writeTo(filer);
        } catch (IOException exception) {
            printError(markerElement, "生成 protobuf payload 提取器失败: " + exception.getMessage());
        }
    }

    private void printError(Element element, String message) {
        messager.printMessage(Diagnostic.Kind.ERROR, message, element);
    }

    private record PayloadField(String hasMethodName, String getterMethodName) {
    }
}
