package quick.start.boot.orm.mybatisplus;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;

import quick.start.boot.orm.governance.error.PersistenceErrorCategory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link MybatisPlusPersistenceErrorDescriptorResolver} 测试。
 */
class MybatisPlusPersistenceErrorDescriptorResolverTest {

    @Test
    void shouldResolveConflict() {
        MybatisPlusPersistenceErrorDescriptorResolver resolver = new MybatisPlusPersistenceErrorDescriptorResolver();

        var descriptor = resolver.resolve(new DataIntegrityViolationException("duplicate"));

        assertTrue(descriptor.isPresent());
        assertEquals(PersistenceErrorCategory.CONFLICT, descriptor.get().category());
    }

    @Test
    void shouldResolveOptimisticLock() {
        MybatisPlusPersistenceErrorDescriptorResolver resolver = new MybatisPlusPersistenceErrorDescriptorResolver();

        var descriptor = resolver.resolve(new OptimisticLockingFailureException("optimistic"));

        assertTrue(descriptor.isPresent());
        assertEquals("MYBATIS_PLUS_OPTIMISTIC_LOCK", descriptor.get().errorCode());
    }

    @Test
    void shouldResolveTransientLockFailure() {
        MybatisPlusPersistenceErrorDescriptorResolver resolver = new MybatisPlusPersistenceErrorDescriptorResolver();

        var descriptor = resolver.resolve(new PessimisticLockingFailureException("deadlock"));

        assertTrue(descriptor.isPresent());
        assertEquals(PersistenceErrorCategory.TRANSIENT, descriptor.get().category());
    }

}
