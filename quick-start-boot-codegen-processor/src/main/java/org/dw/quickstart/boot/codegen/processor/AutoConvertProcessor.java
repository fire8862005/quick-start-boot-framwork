package org.dw.quickstart.boot.codegen.processor;

import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

import javax.annotation.processing.Processor;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;

import com.google.auto.service.AutoService;
import com.squareup.javapoet.AnnotationSpec;
import com.squareup.javapoet.ClassName;
import com.squareup.javapoet.JavaFile;
import com.squareup.javapoet.MethodSpec;
import com.squareup.javapoet.TypeName;
import com.squareup.javapoet.TypeSpec;

import org.dw.quickstart.boot.codegen.annotation.AutoConvert;

/**
 * 根据 source 与 target 类型生成 MapStruct 转换器接口。
 */
@AutoService(Processor.class)
public class AutoConvertProcessor extends CodegenProcessorSupport {

    private final Set<String> generatedTypes = new LinkedHashSet<>();

    @Override
    public SourceVersion getSupportedSourceVersion() {
        return SourceVersion.latestSupported();
    }

    @Override
    public Set<String> getSupportedAnnotationTypes() {
        return Set.of(AutoConvert.class.getCanonicalName());
    }

    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment roundEnv) {
        if (roundEnv.processingOver()) {
            return false;
        }
        for (Element markerElement : roundEnv.getElementsAnnotatedWith(AutoConvert.class)) {
            processMarker(markerElement);
        }
        return true;
    }

    private void processMarker(Element markerElement) {
        if (!isClassOrInterface(markerElement)) {
            printError(markerElement, "@AutoConvert 只能标记类或接口");
            return;
        }
        Optional<TypeElement> sourceElement = readClassValue(markerElement, AutoConvert.class, "source");
        Optional<TypeElement> targetElement = readClassValue(markerElement, AutoConvert.class, "target");
        if (sourceElement.isEmpty()) {
            printError(markerElement, "未找到 @AutoConvert 的 source 类型");
            return;
        }
        if (targetElement.isEmpty()) {
            printError(markerElement, "未找到 @AutoConvert 的 target 类型");
            return;
        }
        generateMapper(markerElement, sourceElement.get(), targetElement.get());
    }

    private void generateMapper(Element markerElement, TypeElement sourceElement, TypeElement targetElement) {
        String mapperName = sourceElement.getSimpleName() + "Mapper";
        String generatedTypeName = generatedPackage(sourceElement) + "." + mapperName;
        if (!generatedTypes.add(generatedTypeName)) {
            return;
        }

        AnnotationSpec mapperAnnotation = AnnotationSpec.builder(ClassName.get("org.mapstruct", "Mapper"))
                .addMember("componentModel", "$S", "spring")
                .addMember("unmappedTargetPolicy", "$T.ERROR", ClassName.get("org.mapstruct", "ReportingPolicy"))
                .build();
        MethodSpec convertMethod = MethodSpec.methodBuilder("convertTo" + targetElement.getSimpleName())
                .addModifiers(Modifier.PUBLIC, Modifier.ABSTRACT)
                .returns(mapperTypeName(targetElement))
                .addParameter(mapperTypeName(sourceElement), "source")
                .build();
        TypeSpec mapperType = TypeSpec.interfaceBuilder(mapperName)
                .addModifiers(Modifier.PUBLIC)
                .addAnnotation(mapperAnnotation)
                .addMethod(convertMethod)
                .build();
        JavaFile javaFile = JavaFile.builder(generatedPackage(sourceElement), mapperType)
                .skipJavaLangImports(true)
                .build();
        writeJavaFile(markerElement, javaFile, "生成 MapStruct 转换器失败");
    }

    private TypeName mapperTypeName(TypeElement typeElement) {
        if (typeElement.getTypeParameters().isEmpty()) {
            return TypeName.get(typeElement.asType());
        }
        return ClassName.get(typeElement);
    }
}
