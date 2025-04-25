package annotationProcessor;

import java.io.IOException;
import java.io.PrintWriter;
import java.util.LinkedHashSet;
import java.util.Set;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.Filer;
import javax.annotation.processing.Messager;
import javax.annotation.processing.ProcessingEnvironment;
import javax.annotation.processing.Processor;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.util.ElementFilter;
import javax.tools.Diagnostic;
import javax.tools.JavaFileObject;

import com.google.auto.service.AutoService;

import annotationProcessor.annotation.EntityRef;
import annotationProcessor.util.StringUtils;

@AutoService(Processor.class)
public class EntityRefProcessor extends AbstractProcessor {

    private Messager messager;
    private Filer filer;

    @Override
    public SourceVersion getSupportedSourceVersion() {
        return SourceVersion.latestSupported();
    }

    @Override
    public Set<String> getSupportedAnnotationTypes() {
        Set<String> types = new LinkedHashSet<>();
        types.add(EntityRef.class.getCanonicalName());//返回该注解处理器支持的注解集合
        return types;
    }

    @Override
    public synchronized void init(ProcessingEnvironment processingEnv) {
        super.init(processingEnv);
        messager = processingEnv.getMessager();
        filer = processingEnv.getFiler();
    }

    @Override
    public boolean process(Set<? extends TypeElement> annotations,
                           RoundEnvironment roundEnv) {
        
        // for (Element element : roundEnv.getElementsAnnotatedWith(EntityRef.class)) {
        //     if (element.getKind() == ElementKind.CLASS) {
        //         TypeElement classElement = (TypeElement) element;
        //         generateRefClass(classElement);
        //     }
        // }

        for (TypeElement annotation : annotations) {
            Set<? extends Element> annotatedElements = roundEnv.getElementsAnnotatedWith(annotation);
            annotatedElements.forEach(this::generateRefClass);
        }
        return true;
    }

    private void generateRefClass(Element classElement) {
        String className = classElement.getSimpleName().toString();
        String packageName = processingEnv.getElementUtils()
            .getPackageOf(classElement).toString();

        try {
            // 生成类似：public class UserRef { public static final String ID = "id"; }
            JavaFileObject file = processingEnv.getFiler()
                    .createSourceFile(packageName + "." + className + "Ref");

            try (PrintWriter out = new PrintWriter(file.openWriter())) {
                out.println("package " + packageName + ";");
                out.println("\npublic class " + className + "Ref {");

                // 为每个getter方法生成字段常量
                for (ExecutableElement method : ElementFilter.methodsIn(
                        classElement.getEnclosedElements())) {

                    if (method.getSimpleName().toString().startsWith("get")) {
                        String fieldName = StringUtils.uncapitalize(
                                method.getSimpleName().toString().substring(3));
                        out.println("    public static final String " +
                                fieldName.toUpperCase() + " = \"" + fieldName + "\";");
                    }
                }

                out.println("}");
            } catch (IOException e) {
                processingEnv.getMessager().printMessage(
                        Diagnostic.Kind.ERROR, "生成引用类失败: " + e.getMessage());
            }
        } catch (IOException e) {
            processingEnv.getMessager().printMessage(
                    Diagnostic.Kind.ERROR, "生成引用类失败: " + e.getMessage());
        }

    }
}