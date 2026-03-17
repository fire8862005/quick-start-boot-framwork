package quick.start.boot.orm.jpa;

import java.util.Map;
import java.util.Optional;

import jakarta.persistence.LockTimeoutException;
import jakarta.persistence.QueryTimeoutException;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.CannotSerializeTransactionException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DeadlockLoserDataAccessException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.dao.TransientDataAccessResourceException;

import quick.start.boot.orm.governance.error.PersistenceErrorCategory;
import quick.start.boot.orm.governance.error.PersistenceErrorDescriptor;
import quick.start.boot.orm.governance.error.PersistenceErrorDescriptorResolver;

/**
 * JPA 错误描述解析器。
 */
public class JpaPersistenceErrorDescriptorResolver implements PersistenceErrorDescriptorResolver {

    @Override
    public Optional<PersistenceErrorDescriptor> resolve(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof OptimisticLockingFailureException) {
                return Optional.of(new PersistenceErrorDescriptor("JPA_OPTIMISTIC_LOCK", PersistenceErrorCategory.CONFLICT, false,
                        current.getMessage(), "jpa", Map.of()));
            }
            if (current instanceof DataIntegrityViolationException || current.getClass().getName().contains("ConstraintViolation")) {
                return Optional.of(new PersistenceErrorDescriptor("JPA_CONFLICT", PersistenceErrorCategory.CONFLICT, false,
                        current.getMessage(), "jpa", Map.of()));
            }
            if (current instanceof CannotAcquireLockException || current instanceof LockTimeoutException
                    || current instanceof QueryTimeoutException || current instanceof org.springframework.dao.QueryTimeoutException
                    || current instanceof PessimisticLockingFailureException
                    || current instanceof DeadlockLoserDataAccessException
                    || current instanceof CannotSerializeTransactionException
                    || current.getClass().getName().contains("Deadlock")) {
                return Optional.of(new PersistenceErrorDescriptor("JPA_TRANSIENT", PersistenceErrorCategory.TRANSIENT, true,
                        current.getMessage(), "jpa", Map.of()));
            }
            if (current instanceof InvalidDataAccessApiUsageException || current instanceof IllegalArgumentException) {
                return Optional.of(new PersistenceErrorDescriptor("JPA_QUERY", PersistenceErrorCategory.QUERY, false,
                        current.getMessage(), "jpa", Map.of()));
            }
            if (current instanceof DataAccessResourceFailureException || current instanceof TransientDataAccessResourceException) {
                return Optional.of(new PersistenceErrorDescriptor("JPA_UNAVAILABLE", PersistenceErrorCategory.UNAVAILABLE,
                        true, current.getMessage(), "jpa", Map.of()));
            }
            current = current.getCause();
        }
        return Optional.empty();
    }

}
