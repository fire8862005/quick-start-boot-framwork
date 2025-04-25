package quick.start.boot.common.orm.core.config;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import quick.start.boot.common.orm.core.RepositoryFactoryManager;
import quick.start.boot.common.orm.core.enums.OrmType;
import quick.start.boot.common.orm.core.factory.RepositoryFactory;

@Configuration
public class OrmAutoConfiguration {

    @Bean
    @ConditionalOnBean(RepositoryFactory.class)
    public RepositoryFactoryManager repositoryFactoryManager(List<RepositoryFactory> repositoryFactories,
                                                             @Value("${app.orm.default-type:JPA}") OrmType defaultOrmType) {
        if (repositoryFactories == null || repositoryFactories.isEmpty()) {
            throw new IllegalStateException("No RepositoryFactory beans found in the application context.");
        }
        return new RepositoryFactoryManager(repositoryFactories, defaultOrmType);
    }


}
