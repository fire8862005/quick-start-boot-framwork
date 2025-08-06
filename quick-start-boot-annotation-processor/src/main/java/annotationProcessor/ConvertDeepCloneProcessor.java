package annotationProcessor;

import java.io.IOException;
import java.io.StringWriter;
import java.io.Writer;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.Filer;
import javax.annotation.processing.Messager;
import javax.annotation.processing.ProcessingEnvironment;
import javax.annotation.processing.Processor;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.Element;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.MirroredTypeException;
import javax.lang.model.type.TypeMirror;
import javax.tools.Diagnostic;
import javax.tools.JavaFileObject;

import com.google.auto.service.AutoService;

import annotationProcessor.annotation.AutoConvert;
import annotationProcessor.annotation.DeepCloneConvert;
import freemarker.template.Configuration;
import freemarker.template.Template;
import freemarker.template.TemplateException;

// @SupportedAnnotationTypes("com.dw.annotationProcessor.annotation.AutoConvert")
// @SupportedSourceVersion(SourceVersion.RELEASE_8)
@AutoService(Processor.class)
public class ConvertDeepCloneProcessor extends AbstractProcessor {

    private Messager messager;
    private Filer filer;

    @Override
    public SourceVersion getSupportedSourceVersion() {
        return SourceVersion.latestSupported();
    }

    @Override
    public Set<String> getSupportedAnnotationTypes() {
        Set<String> types = new LinkedHashSet<>();
        types.add(DeepCloneConvert.class.getCanonicalName());//返回该注解处理器支持的注解集合
        return types;
    }

    @Override
    public synchronized void init(ProcessingEnvironment processingEnv) {
        super.init(processingEnv);
        messager = processingEnv.getMessager();
        filer = processingEnv.getFiler();
    }

    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment roundEnv) {
        for (TypeElement annotation : annotations) {
            Set<? extends Element> annotatedElements = roundEnv.getElementsAnnotatedWith(annotation);
            annotatedElements.forEach(this::generateDeepCloneMapperInterface);
        }
        return true;
    }


    private void generateDeepCloneMapperInterface(Element element) {
        try {
            // 省略模板处理逻辑，这里直接给出简化的处理思路
            String packageName = processingEnv.getElementUtils().getPackageOf(element).getQualifiedName().toString();
            String className = element.getSimpleName().toString();
            // String targetClassName = element.getAnnotation(AutoConvert.class).toDO().getSimpleName();
            String targetClassName = getClassFromAnnotation(element);
            String sourceClassName = className;
            // 使用FreeMarker生成代码

            // 初始化FreeMarker Configuration
            Configuration cfg = new Configuration(Configuration.VERSION_2_3_31);
            // 模板目录路径
            cfg.setClassLoaderForTemplateLoading(this.getClass().getClassLoader(), "/resources/templates/");
            // 获取模板
            Template template = cfg.getTemplate("MapStructDeepCloneTemplate.ftl");

            // 创建数据模型
            Map<String, Object> templateData = new HashMap<>();
            templateData.put("package", packageName);
            templateData.put("className", className);
            templateData.put("targetClass", targetClassName);
            templateData.put("sourceClass", sourceClassName);

            // 将模板和数据模型合并生成代码字符串
            StringWriter out = new StringWriter();
            template.process(templateData, out);

            // 生成的代码字符串
            String generatedCode = out.toString();

            // 写入到文件
            JavaFileObject fileObject = filer.createSourceFile(packageName + "." + className + "DeepCloneMapper");
            try (Writer writer = fileObject.openWriter()) {
                writer.write(generatedCode);
            }
        } catch (IOException e) {
            messager.printMessage(Diagnostic.Kind.ERROR, "Error generating mapper: " + e.getMessage());
        } catch (TemplateException e) {
            throw new RuntimeException(e);
        }
    }


    /**
     * <p>获取注解中的classname</p>
     * <p>能够成功获取这个Class对象的name字段，更别说Class对象。
     * 其中annotationMirror.getElementValues().get(executableElement)返回的是一个Object对象
     * ，所以如果是Class<?>[]类型的话，可以直接进行强转。</p>
     *
     * @param key
     * @return
     */
    private String getClassFromAnnotation(Element key) {
        List<? extends AnnotationMirror> annotationMirrors = key.getAnnotationMirrors();
        for (AnnotationMirror annotationMirror : annotationMirrors) {
            if (AutoConvert.class.getName().equals(annotationMirror.getAnnotationType().toString())) {
                Set<? extends ExecutableElement> keySet = annotationMirror.getElementValues().keySet();
                for (ExecutableElement executableElement : keySet) {
                    if (Objects.equals(executableElement.getSimpleName().toString(), "toDO")) {
                        String clazzName = annotationMirror.getElementValues().get(executableElement).getValue().toString();
                        String[] splitString = clazzName.split("\\.");
                        if (splitString.length > 0) {
                            return splitString[splitString.length - 1];
                        }
                        return null;
                    }
                }
            }
        }
        return null;
    }

    /**
     * <p>获取注解中的classname</p>
     * <p>MirroredTypeException 不能获取Class对象，只能获取相应的ClassName,其次它只能获取Class对象的ClassName
     * ，而不能获取Class数组对象的ClassName，如果想要获取Class数组对象的ClassName
     * ，可以通过MirroredTypesException来获取。</p>
     *
     * @param key
     * @return
     */
    private String getClassFromAnnotationV2(Element key) {
        try {
            key.getAnnotation(AutoConvert.class).toDO();
        } catch (MirroredTypeException e) {
            TypeMirror typeMirror = e.getTypeMirror();
            return typeMirror.toString();
        }
        return null;
    }
}