package org.dw.quickstart.boot.codegen.processor;

import java.io.IOException;
import java.util.Map;
import java.util.Optional;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.Filer;
import javax.annotation.processing.Messager;
import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.AnnotationValue;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import javax.tools.Diagnostic;

import com.squareup.javapoet.JavaFile;

/**
 * 编译期生成处理器的公共基础能力。
 * <p>
 * 这里只封装类型读取、诊断输出和 JavaPoet 写文件，具体生成规则仍由各处理器独立维护，避免不同生成链路互相耦合。
 */
abstract class CodegenProcessorSupport extends AbstractProcessor {

    protected Types types;

    protected Elements elements;

    protected Filer filer;

    protected Messager messager;

    @Override
    public synchronized void init(ProcessingEnvironment processingEnv) {
        super.init(processingEnv);
        this.types = processingEnv.getTypeUtils();
        this.elements = processingEnv.getElementUtils();
        this.filer = processingEnv.getFiler();
        this.messager = processingEnv.getMessager();
    }

    protected Optional<TypeElement> readClassValue(Element annotatedElement, Class<?> annotationType,
            String memberName) {
        for (AnnotationMirror annotationMirror : annotatedElement.getAnnotationMirrors()) {
            if (!annotationType.getCanonicalName().equals(annotationMirror.getAnnotationType().toString())) {
                continue;
            }
            for (Map.Entry<? extends ExecutableElement, ? extends AnnotationValue> entry : annotationMirror
                .getElementValues()
                .entrySet()) {
                if (!entry.getKey().getSimpleName().contentEquals(memberName)) {
                    continue;
                }
                Object value = entry.getValue().getValue();
                if (value instanceof TypeMirror typeMirror) {
                    Element typeElement = types.asElement(typeMirror);
                    if (typeElement instanceof TypeElement classElement) {
                        return Optional.of(classElement);
                    }
                }
            }
        }
        return Optional.empty();
    }

    protected boolean isClassOrInterface(Element element) {
        return element.getKind() == ElementKind.CLASS || element.getKind() == ElementKind.INTERFACE;
    }

    protected String generatedPackage(TypeElement sourceElement) {
        return elements.getPackageOf(sourceElement).getQualifiedName() + ".generated";
    }

    protected void writeJavaFile(Element annotatedElement, JavaFile javaFile, String failureMessage) {
        try {
            javaFile.writeTo(filer);
        }
        catch (IOException exception) {
            printError(annotatedElement, failureMessage + ": " + exception.getMessage());
        }
    }

    protected void printError(Element element, String message) {
        messager.printMessage(Diagnostic.Kind.ERROR, message, element);
    }

}
