package quick.start.boot.sensitive.config;

import java.util.List;

import com.google.auto.service.AutoService;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

import quick.start.boot.sensitive.core.SensitiveService;
import quick.start.boot.sensitive.core.SensitiveStrategy;
import quick.start.boot.sensitive.enums.DefaultSensitiveStrategyEnum;
import quick.start.boot.sensitive.support.DefaultSensitiveService;
import quick.start.boot.sensitive.support.SensitiveStrategyManager;

@AutoConfiguration()
@AutoService(SensitiveStrategyManagerAutoConfiguration.class)
public class SensitiveStrategyManagerAutoConfiguration {

    @Bean
    public SensitiveStrategyManager sensitiveStrategyManager(List<SensitiveStrategy> sensitiveStrategies) {
        return new SensitiveStrategyManager(sensitiveStrategies
                , DefaultSensitiveStrategyEnum.ID_CARD.getSensitiveStrategyName());
    }

    @ConditionalOnMissingBean(SensitiveService.class)
    public SensitiveService SensitiveService() {
        return new DefaultSensitiveService();
    }
}
