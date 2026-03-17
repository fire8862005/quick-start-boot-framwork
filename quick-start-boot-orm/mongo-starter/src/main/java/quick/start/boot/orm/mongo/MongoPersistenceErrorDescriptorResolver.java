package quick.start.boot.orm.mongo;

import java.util.Map;
import java.util.Optional;

import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.TransientDataAccessResourceException;

import quick.start.boot.orm.governance.error.PersistenceErrorCategory;
import quick.start.boot.orm.governance.error.PersistenceErrorDescriptor;
import quick.start.boot.orm.governance.error.PersistenceErrorDescriptorResolver;

/**
 * Mongo 错误描述解析器。
 */
public class MongoPersistenceErrorDescriptorResolver implements PersistenceErrorDescriptorResolver {

    @Override
    public Optional<PersistenceErrorDescriptor> resolve(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof OptimisticLockingFailureException) {
                return Optional.of(new PersistenceErrorDescriptor("MONGO_OPTIMISTIC_LOCK", PersistenceErrorCategory.CONFLICT, false,
                        current.getMessage(), "mongo", Map.of()));
            }
            if (current instanceof DuplicateKeyException || current.getClass().getName().contains("DuplicateKey")) {
                return Optional.of(new PersistenceErrorDescriptor("MONGO_CONFLICT", PersistenceErrorCategory.CONFLICT, false,
                        current.getMessage(), "mongo", Map.of()));
            }
            if (current instanceof InvalidDataAccessApiUsageException || current instanceof IllegalArgumentException) {
                return Optional.of(new PersistenceErrorDescriptor("MONGO_QUERY", PersistenceErrorCategory.QUERY, false,
                        current.getMessage(), "mongo", Map.of()));
            }
            if (current instanceof DataAccessResourceFailureException || current instanceof TransientDataAccessResourceException
                    || current.getClass().getName().contains("MongoTimeout")) {
                return Optional.of(new PersistenceErrorDescriptor("MONGO_UNAVAILABLE", PersistenceErrorCategory.UNAVAILABLE,
                        true, current.getMessage(), "mongo", Map.of()));
            }
            current = current.getCause();
        }
        return Optional.empty();
    }

}
