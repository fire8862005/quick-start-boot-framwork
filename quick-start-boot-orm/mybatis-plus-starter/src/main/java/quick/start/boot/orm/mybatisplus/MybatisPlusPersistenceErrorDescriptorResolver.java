package quick.start.boot.orm.mybatisplus;

import java.util.Map;
import java.util.Optional;

import org.mybatis.spring.MyBatisSystemException;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.CannotSerializeTransactionException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DeadlockLoserDataAccessException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.dao.TransientDataAccessResourceException;

import quick.start.boot.orm.governance.error.PersistenceErrorCategory;
import quick.start.boot.orm.governance.error.PersistenceErrorDescriptor;
import quick.start.boot.orm.governance.error.PersistenceErrorDescriptorResolver;

/**
 * MyBatis Plus 错误描述解析器。
 */
public class MybatisPlusPersistenceErrorDescriptorResolver implements PersistenceErrorDescriptorResolver {

    @Override
    public Optional<PersistenceErrorDescriptor> resolve(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof OptimisticLockingFailureException) {
                return Optional.of(new PersistenceErrorDescriptor("MYBATIS_PLUS_OPTIMISTIC_LOCK",
                        PersistenceErrorCategory.CONFLICT, false, current.getMessage(), "mybatis-plus", Map.of()));
            }
            if (current instanceof DataIntegrityViolationException || current.getClass().getName().contains("ConstraintViolation")) {
                return Optional.of(new PersistenceErrorDescriptor("MYBATIS_PLUS_CONFLICT", PersistenceErrorCategory.CONFLICT,
                        false, current.getMessage(), "mybatis-plus", Map.of()));
            }
            if (current instanceof CannotAcquireLockException || current instanceof PessimisticLockingFailureException
                    || current instanceof DeadlockLoserDataAccessException
                    || current instanceof CannotSerializeTransactionException
                    || current instanceof QueryTimeoutException
                    || current.getClass().getName().contains("Deadlock")) {
                return Optional.of(new PersistenceErrorDescriptor("MYBATIS_PLUS_TRANSIENT",
                        PersistenceErrorCategory.TRANSIENT, true, current.getMessage(), "mybatis-plus", Map.of()));
            }
            if (current instanceof InvalidDataAccessApiUsageException || current instanceof IllegalArgumentException) {
                return Optional.of(new PersistenceErrorDescriptor("MYBATIS_PLUS_QUERY", PersistenceErrorCategory.QUERY, false,
                        current.getMessage(), "mybatis-plus", Map.of()));
            }
            if (current instanceof DataAccessResourceFailureException || current instanceof TransientDataAccessResourceException
                    || current instanceof MyBatisSystemException) {
                return Optional.of(new PersistenceErrorDescriptor("MYBATIS_PLUS_UNAVAILABLE",
                        PersistenceErrorCategory.UNAVAILABLE, true, current.getMessage(), "mybatis-plus", Map.of()));
            }
            current = current.getCause();
        }
        return Optional.empty();
    }

}
