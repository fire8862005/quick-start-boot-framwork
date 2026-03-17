package quick.start.boot.orm.governance.audit;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * {@link AuditContext} 测试。
 */
class AuditContextTest {

    @Test
    void shouldUseSystemDefaultValues() {
        AuditContext auditContext = AuditContext.system();

        assertEquals("SYSTEM", auditContext.principal());
        assertFalse(auditContext.attributes().containsKey("x"));
    }

    @Test
    void shouldKeepNonStringPrincipal() {
        AuditContext auditContext = new AuditContext(123L, null, null);

        assertEquals(123L, auditContext.principal());
    }

}
