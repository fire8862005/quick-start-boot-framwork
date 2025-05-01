package quick.start.boot.sensitive.support;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import quick.start.boot.sensitive.core.SensitiveStrategy;

public class SensitiveStrategyManager {
    protected static final Log log = LogFactory.getLog(SensitiveStrategyManager.class);

    private final Map<String, SensitiveStrategy> sensitiveStrategies;
    private final String defaultSensitiveStrategyName;

    public SensitiveStrategyManager(List<SensitiveStrategy> sensitiveStrategies, String defaultSensitiveStrategyName) {
        this.sensitiveStrategies = sensitiveStrategies.stream()
                .collect(Collectors.toMap(SensitiveStrategy::getSensitiveStrategyName, Function.identity()));
        this.defaultSensitiveStrategyName = defaultSensitiveStrategyName;
    }

    public SensitiveStrategy createSensitiveStrategy(String sensitiveStrategyName) {
        SensitiveStrategy sensitiveStrategy = this.sensitiveStrategies.get(sensitiveStrategyName);
        SensitiveStrategy defaultSensitiveStrategy = this.sensitiveStrategies.get(this.defaultSensitiveStrategyName);
        if (sensitiveStrategy == null) {
            log.warn("No sensitiveStrategy found for sensitiveStrategyName:{},choose the defaultSensitiveStrategy. "
                    + sensitiveStrategyName);
            if (defaultSensitiveStrategy == null) {
                throw new IllegalStateException("No sensitiveStrategy found for sensitiveStrategyName: "
                        + sensitiveStrategyName);
            }
            return defaultSensitiveStrategy;
        }
        return sensitiveStrategy;
    }
}