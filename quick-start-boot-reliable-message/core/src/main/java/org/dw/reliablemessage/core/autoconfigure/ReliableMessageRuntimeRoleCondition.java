package org.dw.reliablemessage.core.autoconfigure;

import java.util.Arrays;

import org.springframework.boot.autoconfigure.condition.ConditionMessage;
import org.springframework.boot.autoconfigure.condition.ConditionOutcome;
import org.springframework.boot.autoconfigure.condition.SpringBootCondition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.io.Resource;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.util.ClassUtils;

/**
 * reliable-message 运行角色条件。
 * <p>
 * 新 provider starter 优先通过 classpath resource 暴露 producer / consumer 角色；
 * provider-specific marker class 仅作为现有 starter 的兼容路径，避免 store、lock、autoconfigure
 * 多个模块各自维护一份 provider 清单。
 */
abstract class ReliableMessageRuntimeRoleCondition extends SpringBootCondition {

    private final String markerResource;
    private final String[] legacyMarkerClasses;

    ReliableMessageRuntimeRoleCondition(String markerResource, String... legacyMarkerClasses) {
        this.markerResource = markerResource;
        this.legacyMarkerClasses = legacyMarkerClasses;
    }

    @Override
    public ConditionOutcome getMatchOutcome(ConditionContext context, AnnotatedTypeMetadata metadata) {
        ClassLoader classLoader = context.getClassLoader();
        String conditionName = getClass().getSimpleName();
        if (hasMarkerResource(context)) {
            return ConditionOutcome.match(ConditionMessage.forCondition(conditionName)
                    .found("runtime role marker resource")
                    .items(markerResource));
        }
        String matchedClass = Arrays.stream(legacyMarkerClasses)
                .filter(className -> ClassUtils.isPresent(className, classLoader))
                .findFirst()
                .orElse("");
        if (!matchedClass.isBlank()) {
            return ConditionOutcome.match(ConditionMessage.forCondition(conditionName)
                    .found("legacy starter marker class")
                    .items(matchedClass));
        }
        return ConditionOutcome.noMatch(ConditionMessage.forCondition(conditionName)
                .didNotFind("runtime role marker resource or legacy starter marker class")
                .items(markerResource));
    }

    private boolean hasMarkerResource(ConditionContext context) {
        Resource resource = context.getResourceLoader().getResource("classpath:" + markerResource);
        try {
            return resource.exists();
        } catch (RuntimeException ex) {
            return false;
        }
    }
}
