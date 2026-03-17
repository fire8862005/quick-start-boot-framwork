package quick.start.boot.orm.governance.error;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link CompositePersistenceErrorDescriptorResolver} 测试。
 */
class CompositePersistenceErrorDescriptorResolverTest {

    @Test
    void shouldResolveFirstMatchedDescriptor() {
        CompositePersistenceErrorDescriptorResolver resolver = new CompositePersistenceErrorDescriptorResolver(List.of(
                throwable -> Optional.empty(),
                throwable -> Optional.of(new PersistenceErrorDescriptor("JPA_CONFLICT", PersistenceErrorCategory.CONFLICT,
                        false, "conflict", "jpa", java.util.Map.of("k", "v")))));

        PersistenceErrorDescriptor descriptor = resolver.resolveOrUnknown(new IllegalStateException("boom"));

        assertEquals("JPA_CONFLICT", descriptor.errorCode());
        assertEquals(PersistenceErrorCategory.CONFLICT, descriptor.category());
    }

    @Test
    void shouldFallbackToUnknownDescriptor() {
        CompositePersistenceErrorDescriptorResolver resolver = new CompositePersistenceErrorDescriptorResolver(List.of());

        PersistenceErrorDescriptor descriptor = resolver.resolveOrUnknown(new IllegalStateException("boom"));

        assertEquals("PERSISTENCE_UNKNOWN", descriptor.errorCode());
        assertEquals(PersistenceErrorCategory.UNKNOWN, descriptor.category());
    }

}
