package annotationProcessor;

import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.Processor;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.ElementFilter;
import javax.tools.Diagnostic;
import javax.tools.JavaFileObject;

import com.google.auto.service.AutoService;

import annotationProcessor.annotation.ProtobufEnvelope;

@AutoService(Processor.class)
public class PayloadExtractorGenerator extends AbstractProcessor {

    @Override
    public Set<String> getSupportedAnnotationTypes() {
        return Collections.singleton(ProtobufEnvelope.class.getCanonicalName());
    }

    @Override
    public SourceVersion getSupportedSourceVersion() {
        return SourceVersion.latestSupported();
    }

    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment roundEnv) {
        for (Element element : roundEnv.getElementsAnnotatedWith(ProtobufEnvelope.class)) {
            if (!(element instanceof TypeElement)) continue;

            AnnotationMirror mirror = findAnnotation(element, ProtobufEnvelope.class);
            if (mirror == null) continue;

            TypeMirror envelopeType = getAnnotationValueAsType(mirror, "value");
            if (envelopeType instanceof DeclaredType) {
                TypeElement envelopeElement = (TypeElement) ((DeclaredType) envelopeType).asElement();
                generateExtractor(envelopeElement);
            }
        }
        return true;
    }

    private void generateExtractor(TypeElement envelopeElement) {
        String targetPkg = processingEnv.getElementUtils().getPackageOf(envelopeElement).toString() + ".generated";
        String simpleName = envelopeElement.getSimpleName().toString();
        String className = simpleName + "PayloadExtractor";
        String fullClassName = envelopeElement.getQualifiedName().toString(); // e.g., pkg.Outer.Inner

        List<OneofField> fields = extractOneofFields(envelopeElement);

        try {
            JavaFileObject file = processingEnv.getFiler().createSourceFile(targetPkg + "." + className);
            PrintWriter out = new PrintWriter(file.openWriter());
            out.println("package " + targetPkg + ";\n");
            out.println("import com.google.protobuf.GeneratedMessageV3;\n");
            // Do NOT import the envelope class — use fully qualified name in method signature
            out.println("public final class " + className + " {");
            out.println("    public static GeneratedMessageV3 extract(" + fullClassName + " envelope) {");
            for (OneofField f : fields) {
                out.println("        if (envelope.has" + f.capName + "()) return envelope.get" + f.capName + "();");
            }
            out.println("        return null;");
            out.println("    }");
            out.println("}");
            out.close();
        } catch (Exception e) {
            processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR, "Failed to generate extractor: " + e.getMessage());
        }
    }

    private List<OneofField> extractOneofFields(TypeElement type) {
        Map<String, ExecutableElement> getters = new HashMap<>();
        Set<String> hassers = new HashSet<>();

        for (ExecutableElement m : ElementFilter.methodsIn(type.getEnclosedElements())) {
            String name = m.getSimpleName().toString();
            if (!m.getParameters().isEmpty()) continue;
            if (name.startsWith("has") && name.length() > 3 && !name.equals("hasField")) {
                hassers.add(name.substring(3));
            } else if (name.startsWith("get") && name.length() > 3) {
                getters.put(name.substring(3), m);
            }
        }

        List<OneofField> fields = new ArrayList<>();
        for (String capName : hassers) {
            ExecutableElement getter = getters.get(capName);
            if (getter != null && isProtobufMessage(getter.getReturnType())) {
                fields.add(new OneofField(capName));
            }
        }
        return fields;
    }

    private boolean isProtobufMessage(TypeMirror type) {
        if (!(type instanceof DeclaredType)) return false;
        TypeElement el = (TypeElement) ((DeclaredType) type).asElement();
        TypeMirror superclass = el.getSuperclass();
        if (superclass instanceof DeclaredType) {
            return ((DeclaredType) superclass).asElement().getSimpleName().contentEquals("GeneratedMessageV3");
        }
        return false;
    }

    // --- 工具方法 ---
    private AnnotationMirror findAnnotation(Element e, Class<?> annClass) {
        for (AnnotationMirror m : e.getAnnotationMirrors()) {
            if (m.getAnnotationType().toString().equals(annClass.getCanonicalName())) {
                return m;
            }
        }
        return null;
    }

    private TypeMirror getAnnotationValueAsType(AnnotationMirror am, String key) {
        for (var entry : am.getElementValues().entrySet()) {
            if (entry.getKey().getSimpleName().contentEquals(key)) {
                Object value = entry.getValue().getValue();

                if (value instanceof String) {
                    String className = (String) value;
                    TypeElement typeElement = findTypeElement(className);
                    if (typeElement != null) {
                        return typeElement.asType();
                    } else {
                        processingEnv.getMessager().printMessage(
                                Diagnostic.Kind.ERROR,
                                "Type not found: " + className
                        );
                        return null;
                    }
                }

                if (value instanceof TypeMirror) {
                    return (TypeMirror) value;
                }

                processingEnv.getMessager().printMessage(
                        Diagnostic.Kind.WARNING,
                        "Unexpected annotation value type: " + (value != null ? value.getClass() : "null")
                );
                return null;
            }
        }
        return null;
    }

    /**
     * 支持查找内部类：接受 "pkg.Outer.Inner" 形式
     */
    private TypeElement findTypeElement(String qualifiedName) {
        // First, try as top-level class
        TypeElement te = processingEnv.getElementUtils().getTypeElement(qualifiedName);
        if (te != null) {
            return te;
        }

        // If contains '.', treat as outer.inner
        int lastDot = qualifiedName.lastIndexOf('.');
        if (lastDot <= 0) {
            return null;
        }

        String outerName = qualifiedName.substring(0, lastDot);
        String innerSimpleName = qualifiedName.substring(lastDot + 1);

        TypeElement outer = processingEnv.getElementUtils().getTypeElement(outerName);
        if (outer == null) {
            return null;
        }

        // Search enclosed elements for matching inner class
        for (Element enclosed : outer.getEnclosedElements()) {
            if (enclosed.getKind() == ElementKind.CLASS &&
                    enclosed.getSimpleName().contentEquals(innerSimpleName)) {
                return (TypeElement) enclosed;
            }
        }

        return null;
    }

    static class OneofField {
        final String capName; // e.g., "SensorData"
        OneofField(String capName) { this.capName = capName; }
    }
}