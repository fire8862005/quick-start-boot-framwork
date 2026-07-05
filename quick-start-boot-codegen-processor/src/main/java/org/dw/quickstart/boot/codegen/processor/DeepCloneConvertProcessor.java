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

import org.dw.quickstart.boot.codegen.annotation.DeepCloneConvert;

/**
 * 根据指定类型生成 MapStruct 深拷贝转换器接口。
 */
@AutoService(Processor.class)
public class DeepCloneConvertProcessor extends CodegenProcessorSupport {

    private final Set<String> generatedTypes = new LinkedHashSet<>();

    @Override
    public SourceVersion getSupportedSourceVersion() {
        return SourceVersion.latestSupported();
    }

    @Override
    public Set<String> getSupportedAnnotationTypes() {
        return Set.of(DeepCloneConvert.class.getCanonicalName());
    }

    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment roundEnv) {
        if (roundEnv.processingOver()) {
            return false;
        }
        for (Element markerElement : roundEnv.getElementsAnnotatedWith(DeepCloneConvert.class)) {
            processMarker(markerElement);
        }
        return true;
    }

    private void processMarker(Element markerElement) {
        if (!isClassOrInterface(markerElement)) {
            printError(markerElement, "@DeepCloneConvert 只能标记类或接口");
            return;
        }
        Optional<TypeElement> sourceElement = readClassValue(markerElement, DeepCloneConvert.class, "value");
        if (sourceElement.isEmpty()) {
            printError(markerElement, "未找到 @DeepCloneConvert 的 value 类型");
            return;
        }
        generateMapper(markerElement, sourceElement.get());
    }

    private void generateMapper(Element markerElement, TypeElement sourceElement) {
        String mapperName = sourceElement.getSimpleName() + "DeepCloneMapper";
        String generatedTypeName = generatedPackage(sourceElement) + "." + mapperName;
        if (!generatedTypes.add(generatedTypeName)) {
            return;
        }

        AnnotationSpec mapperAnnotation = AnnotationSpec.builder(ClassName.get("org.mapstruct", "Mapper"))
                .addMember("componentModel", "$S", "spring")
                .addMember("mappingControl", "$T.class", ClassName.get("org.mapstruct.control", "DeepClone"))
                .build();
        MethodSpec cloneMethod = MethodSpec.methodBuilder("deepClone")
                .addModifiers(Modifier.PUBLIC, Modifier.ABSTRACT)
                .returns(TypeName.get(sourceElement.asType()))
                .addParameter(TypeName.get(sourceElement.asType()), "source")
                .build();
        TypeSpec mapperType = TypeSpec.interfaceBuilder(mapperName)
                .addModifiers(Modifier.PUBLIC)
                .addAnnotation(mapperAnnotation)
                .addMethod(cloneMethod)
                .build();
        JavaFile javaFile = JavaFile.builder(generatedPackage(sourceElement), mapperType)
                .skipJavaLangImports(true)
                .build();
        writeJavaFile(markerElement, javaFile, "生成 MapStruct 深拷贝转换器失败");
    }
}
