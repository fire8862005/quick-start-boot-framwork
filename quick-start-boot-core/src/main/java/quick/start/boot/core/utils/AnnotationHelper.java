package quick.start.boot.core.utils;

import java.lang.annotation.Annotation;
import java.util.Objects;

import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerExecutionChain;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class AnnotationHelper {

    private final RequestMappingHandlerMapping requestMappingHandlerMapping;

    /**
     * 获取请求接口入口 Controller 方法声明上指定的注解。
     * @param request http 诗求
     * @param aclass 指定的注解类型
     * @return 注解实例
     * @param <A> 注解类型
     * @author Wei Ding
     * @date 2024/3/28 17:04
     * @since 1.0.0
     */

    public <A extends Annotation> A getAnnotationForHttpRequest(HttpServletRequest request, Class<A> aclass) {
        HandlerExecutionChain handler;
        try {
            handler = requestMappingHandlerMapping.getHandler(request);
        }
        catch (Exception e) {
            log.error("systemException.", e);

            throw new RuntimeException(e);
        }
        if (Objects.isNull(handler)) {
            return null;
        }
        HandlerMethod handlerMethod = (HandlerMethod) Objects.requireNonNull(handler).getHandler();
        return Objects.requireNonNull(handlerMethod.getMethod()).getAnnotation(aclass);
    }

    /**
     * 判断请求接口入口 Controller 方法声明上是否有指定的注解。
     * @param request http 诗求
     * @param aclass 指定的注解类型
     * @return 如果存在则返回<code>true</code>;否则，返回<code>false</code>
     * @param <A> 注解类型
     * @author Wei Ding
     * @date 2024/3/28 17:11
     * @since 1.0.0
     */
    public <A extends Annotation> boolean isAnnotationExsistOnHttpRequest(HttpServletRequest request, Class<A> aclass) {
        HandlerExecutionChain handler;
        try {
            handler = requestMappingHandlerMapping.getHandler(request);
        }
        catch (Exception e) {
            log.error("systemException.", e);
            throw new RuntimeException(e);
        }
        if (Objects.isNull(handler)) {
            return false;
        }
        HandlerMethod handlerMethod = (HandlerMethod) Objects.requireNonNull(handler).getHandler();
        return Objects.nonNull(Objects.requireNonNull(handlerMethod.getMethod()).getAnnotation(aclass));
    }

}
