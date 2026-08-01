package quick.start.boot.core.aop.aspect;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StopWatch;

import quick.start.boot.core.aop.annotation.TimeMeasuring;

/**
 * 注解统计任意方法耗时 {@link TimeMeasuring}
 */
@Aspect
@Component
public class TimeMeasuringAspect {

    private static final Logger LOGGER = LoggerFactory.getLogger(TimeMeasuringAspect.class);

    @Around("@annotation(timeMeasuring)")
    public Object measureExecutionTime(ProceedingJoinPoint joinPoint, TimeMeasuring timeMeasuring) throws Throwable {
        StopWatch stopWatch = new StopWatch();
        stopWatch.start();
        try {
            return joinPoint.proceed();
        }
        finally {
            stopWatch.stop();
            String className = joinPoint.getTarget().getClass().getSimpleName();
            String methodName = joinPoint.getSignature().getName();
            LOGGER.info("Method [{}#{}] execution time: {}ms", className, methodName, stopWatch.getTotalTimeMillis());
        }
    }

}