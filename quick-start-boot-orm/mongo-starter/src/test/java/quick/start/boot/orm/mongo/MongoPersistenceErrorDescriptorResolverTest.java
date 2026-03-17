package quick.start.boot.orm.mongo;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;

import quick.start.boot.orm.governance.error.PersistenceErrorCategory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link MongoPersistenceErrorDescriptorResolver} 测试。
 */
class MongoPersistenceErrorDescriptorResolverTest {

    @Test
    void shouldResolveDuplicateKey() {
        MongoPersistenceErrorDescriptorResolver resolver = new MongoPersistenceErrorDescriptorResolver();

        var descriptor = resolver.resolve(new DuplicateKeyException("duplicate"));

        assertTrue(descriptor.isPresent());
        assertEquals(PersistenceErrorCategory.CONFLICT, descriptor.get().category());
    }

    @Test
    void shouldResolveOptimisticLock() {
        MongoPersistenceErrorDescriptorResolver resolver = new MongoPersistenceErrorDescriptorResolver();

        var descriptor = resolver.resolve(new OptimisticLockingFailureException("optimistic"));

        assertTrue(descriptor.isPresent());
        assertEquals("MONGO_OPTIMISTIC_LOCK", descriptor.get().errorCode());
    }

}
