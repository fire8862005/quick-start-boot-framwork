package org.dw.idempotent;

/** 业务可能已完成，但租约过期或被替换，无法安全确认幂等记录。 */
public class IdempotentLeaseLostException extends RuntimeException {

    public IdempotentLeaseLostException(String resource) {
        super("Idempotent execution lease lost: " + resource);
    }

}
