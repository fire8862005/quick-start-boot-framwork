package quick.start.boot.core.exception;

import org.junit.jupiter.api.Test;
import org.springframework.util.ClassUtils;

import static org.assertj.core.api.Assertions.assertThat;

class CoreDependencyBoundaryTest {

    @Test
    void coreRunsWithoutWebOrValidationApis() {
        ClassLoader loader = getClass().getClassLoader();
        for (String type : new String[] { "org.springframework.web.servlet.DispatcherServlet",
                "org.springframework.web.client.RestTemplate", "jakarta.servlet.Servlet",
                "jakarta.validation.Validation", "org.apache.catalina.startup.Tomcat" }) {
            assertThat(ClassUtils.isPresent(type, loader)).as(type).isFalse();
        }
    }

}
