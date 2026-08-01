package quick.start.boot.core.utils;

import java.io.FileWriter;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Paths;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Sets;
import com.google.common.reflect.ClassPath;

import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.util.ObjectUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.extern.slf4j.Slf4j;

/**
 * <p>
 * AnnotationScanner . 项目运行时，打印出所有满足要求的有指定注解的类或者没有指定注解的类
 * <p>
 * change history:
 *
 * <pre>
 * date         defect       person          comments
 * --------------------------------------------------------------------------------
 * 2024/4/19    ********     Wei Ding    create file.
 * </pre>
 *
 * @author Wei Ding
 * @date 2024/4/19 17:21
 * @copyright 2024, xxx Co., Ltd. All Rights Reserved.
 * @since 1.0.0
 */
@Component
@Slf4j
public class AnnotationScanner implements CommandLineRunner {

    @Override
    public void run(String... args) throws Exception {

        Set<ClassPath.ClassInfo> classes = ClassPath.from(ClassLoader.getSystemClassLoader())
            .getTopLevelClassesRecursive("xx.xx.xx");// 替换为你的包名

        Set<ClassPath.ClassInfo> classes1 = ClassPath.from(ClassLoader.getSystemClassLoader())
            .getTopLevelClassesRecursive("xx.xx.xx");// 替换为你的包名

        // 合并两个不可变Set
        ImmutableSet<ClassPath.ClassInfo> combinedSet = ImmutableSet.<ClassPath.ClassInfo>builder()
            .addAll(classes)
            .addAll(classes1)
            .build();
        Set<String> outputLines = Sets.newHashSet();

        Set<String> outputLines1 = Sets.newHashSet();
        int index = 0;
        log.info("combinedset:[{}]", combinedSet.size());
        for (ClassPath.ClassInfo classInfo : combinedSet) {
            index++;
            String className = classInfo.getName();

            // log.info("classInfo:[{}}:{}}]",className,index);
            // if(className.endsWith("ontroller")){
            Class<?> clazz = Class.forName(className);
            if (clazz.isAnnotationPresent(RestController.class)) {
                for (Method method : clazz.getDeclaredMethods()) {
                    Component methodAnnotationPresentTimeMeasuring = method.getAnnotation(Component.class);
                    if (ObjectUtils.isEmpty(methodAnnotationPresentTimeMeasuring)) {

                        // 没有TimeMeasuring的接口
                        PostMapping postMapping = method.getAnnotation(PostMapping.class);
                        if (!ObjectUtils.isEmpty(postMapping)) {
                            String methodName = method.getName();
                            String outputLine = clazz.getSimpleName() + "#" + methodName + "#" + postMapping.value()[0]
                                    + "#" + "N/A";
                            outputLines.add(outputLine);
                        }
                        else {

                            RequestMapping requestMapping = method.getAnnotation(RequestMapping.class);
                            if (!ObjectUtils.isEmpty(requestMapping)) {
                                String methodName = method.getName();
                                String outputLine = clazz.getSimpleName() + "#" + methodName + "#"
                                        + requestMapping.value()[0] + "#" + "N/A" + "#" + "RequestMapping";
                                outputLines.add(outputLine);
                            }
                            else {
                                String methodName = method.getName();
                                String outputLine = clazz.getSimpleName() + "#" + methodName;
                                outputLines1.add(outputLine);
                            }
                        }
                    }
                    else {

                        // 没有TimeMeasuring的接口
                        PostMapping postMapping = method.getAnnotation(PostMapping.class);
                        if (!ObjectUtils.isEmpty(postMapping)) {
                            String methodName = method.getName();
                            String outputLine = clazz.getSimpleName() + "#" + methodName + "#" + postMapping.value()[0]
                                    + "#" + methodAnnotationPresentTimeMeasuring.value();

                            outputLines.add(outputLine);
                        }
                        else {
                            RequestMapping requestMapping = method.getAnnotation(RequestMapping.class);
                            if (!ObjectUtils.isEmpty(requestMapping)) {
                                String methodName = method.getName();
                                String outputLine = clazz.getSimpleName() + "#" + methodName + "#"
                                        + requestMapping.value()[0] + "#" + methodAnnotationPresentTimeMeasuring.value()
                                        + "#" + "RequestMapping";
                                outputLines.add(outputLine);
                            }
                            else {
                                String methodName = method.getName();
                                String outputLine = clazz.getSimpleName() + "#" + methodName;
                                outputLines1.add(outputLine);
                            }
                        }
                    }
                }
            }
        }

        writeToFile(sortFile(outputLines));
        writeToFile1(outputLines1);
    }

    private static void writeToFile(List<String> lines) throws IOException {
        try (FileWriter writer = new FileWriter(Paths.get("noTransactioncode.txt").toFile())) {
            for (String line : lines) {
                writer.write(line + "\n");
            }
        }
    }

    private static void writeToFile1(Set<String> lines) throws IOException {
        try (FileWriter writer = new FileWriter(Paths.get("noPostMapping.txt").toFile())) {
            for (String line : lines) {
                writer.write(line + "\n");
            }
        }
    }

    private static List<String> sortFile(Set<String> lines) {
        return lines.stream().sorted(new Comparator<String>() {
            @Override
            public int compare(String s1, String s2) {
                int i1 = s1.indexOf('#');
                int i2 = s2.indexOf('#');

                // 如果两个字符串部没有'#'，则按照自然顺序排序
                if (i1 == -1 && i2 == -1) {
                    return s1.compareTo(s2);
                }

                // 如果只有一个字符串包含'#'，包含'#'的排在前面
                if (i1 == -1) {
                    return 1;
                }
                if (i2 == -1) {
                    return -1;
                }

                // 比较'#'前面的部分
                return s1.substring(0, i1).compareTo(s2.substring(0, i2));
            }
        }).collect(Collectors.toList());
    }

}
