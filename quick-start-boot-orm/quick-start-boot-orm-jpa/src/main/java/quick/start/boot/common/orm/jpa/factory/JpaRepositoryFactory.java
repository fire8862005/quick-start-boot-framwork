package quick.start.boot.common.orm.jpa.factory;

import java.io.Serializable;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.stereotype.Component;

import jakarta.persistence.EntityManager;
import quick.start.boot.common.orm.core.enums.OrmType;
import quick.start.boot.common.orm.core.factory.RepositoryFactory;
import quick.start.boot.common.orm.core.repository.BaseRepository;
import quick.start.boot.common.orm.jpa.adapter.JpaRepositoryAdapter;

@Component
@ConditionalOnClass(name = "org.springframework.data.jpa.repository.JpaRepository")
public class JpaRepositoryFactory implements RepositoryFactory {

    private final Map<Class<?>, BaseRepository> repositoryCache = new ConcurrentHashMap<>();
    private final EntityManager entityManager;

    public JpaRepositoryFactory(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public <T, ID extends Serializable> BaseRepository<T, ID> getRepository(Class<T> entityClass) {
        return (BaseRepository<T, ID>) repositoryCache.computeIfAbsent(entityClass, cls ->
                new JpaRepositoryAdapter<>(entityClass, entityManager));
    }

    @Override
    public OrmType getType() {
        return OrmType.JPA;
    }

}
