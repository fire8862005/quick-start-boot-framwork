package quick.start.boot.orm.jpa;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;

import quick.start.boot.orm.governance.error.PersistenceErrorCategory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link JpaPersistenceErrorDescriptorResolver} 测试。
 */
class JpaPersistenceErrorDescriptorResolverTest {

    @Test
    void shouldResolveConflict() {
        JpaPersistenceErrorDescriptorResolver resolver = new JpaPersistenceErrorDescriptorResolver();

        var descriptor = resolver.resolve(new DataIntegrityViolationException("duplicate"));

        assertTrue(descriptor.isPresent());
        assertEquals(PersistenceErrorCategory.CONFLICT, descriptor.get().category());
    }

    @Test
    void shouldResolveOptimisticLock() {
        JpaPersistenceErrorDescriptorResolver resolver = new JpaPersistenceErrorDescriptorResolver();

        var descriptor = resolver.resolve(new OptimisticLockingFailureException("optimistic"));

        assertTrue(descriptor.isPresent());
        assertEquals("JPA_OPTIMISTIC_LOCK", descriptor.get().errorCode());
    }

    @Test
    void shouldResolveTransientLockFailure() {
        JpaPersistenceErrorDescriptorResolver resolver = new JpaPersistenceErrorDescriptorResolver();

        var descriptor = resolver.resolve(new PessimisticLockingFailureException("deadlock"));

        assertTrue(descriptor.isPresent());
        assertEquals(PersistenceErrorCategory.TRANSIENT, descriptor.get().category());
    }

}
