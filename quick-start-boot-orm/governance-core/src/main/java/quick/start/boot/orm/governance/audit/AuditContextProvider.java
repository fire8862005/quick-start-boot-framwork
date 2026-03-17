package quick.start.boot.orm.governance.audit;

/**
 * 审计上下文提供者。
 */
@FunctionalInterface
public interface AuditContextProvider {

    /**
     * 获取当前审计上下文。
     *
     * @return 审计上下文
     */
    AuditContext currentAuditContext();

}
