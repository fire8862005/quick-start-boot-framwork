package quick.start.boot.common.orm.core;

import java.io.Serializable;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.core.annotation.AnnotatedElementUtils;

import quick.start.boot.common.orm.core.annotation.OrmStrategy;
import quick.start.boot.common.orm.core.enums.OrmType;
import quick.start.boot.common.orm.core.factory.RepositoryFactory;
import quick.start.boot.common.orm.core.repository.BaseRepository;


public class RepositoryFactoryManager {
    private final Map<OrmType, RepositoryFactory> factories;
    private final OrmType defaultOrmType;

    public RepositoryFactoryManager(List<RepositoryFactory> repositoryFactories, OrmType defaultOrmType) {
        this.factories = repositoryFactories.stream()
                .collect(Collectors.toMap(RepositoryFactory::getType, Function.identity()));
        this.defaultOrmType = defaultOrmType;
    }

    public <T, ID extends Serializable> BaseRepository<T, ID> createRepository(Class<T> entityClass) {
        OrmType ormType = getOrmTypeForEntity(entityClass);
        RepositoryFactory factory = factories.get(ormType);
        if (factory == null) {
            throw new IllegalStateException("No repository factory found for ORM type: " + ormType);
        }
        return factory.getRepository(entityClass);
    }

    private <T> OrmType getOrmTypeForEntity(Class<T> entityClass) {
        OrmStrategy ormStrategy = AnnotatedElementUtils.findMergedAnnotation(entityClass, OrmStrategy.class);
        return ormStrategy != null ? ormStrategy.value() : defaultOrmType;
    }
}
