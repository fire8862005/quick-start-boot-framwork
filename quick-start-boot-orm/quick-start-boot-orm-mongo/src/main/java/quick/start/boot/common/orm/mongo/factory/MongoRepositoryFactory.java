package quick.start.boot.common.orm.mongo.factory;

import java.io.Serializable;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;

import quick.start.boot.common.orm.core.enums.OrmType;
import quick.start.boot.common.orm.core.factory.RepositoryFactory;
import quick.start.boot.common.orm.core.repository.BaseRepository;
import quick.start.boot.common.orm.mongo.adapter.MongoRepositoryAdapter;

@Component
@ConditionalOnClass(name = "org.springframework.data.mongodb.repository.MongoRepository")
public class MongoRepositoryFactory implements RepositoryFactory {

    private final Map<Class<?>, BaseRepository> repositoryCache = new ConcurrentHashMap<>();
    private final MongoTemplate mongoTemplate;

    public MongoRepositoryFactory(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public <T, ID extends Serializable> BaseRepository<T, ID> getRepository(Class<T> entityClass) {
        return (BaseRepository<T, ID>) repositoryCache.computeIfAbsent(entityClass,
                cls -> new MongoRepositoryAdapter<>(entityClass, mongoTemplate));
    }

    @Override
    public OrmType getType() {
        return OrmType.MONGO_DB;
    }
}
