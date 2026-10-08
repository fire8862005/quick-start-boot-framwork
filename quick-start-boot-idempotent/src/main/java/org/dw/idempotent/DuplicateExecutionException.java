package org.dw.idempotent;

public class DuplicateExecutionException extends RuntimeException {

    public DuplicateExecutionException(String resource) {
        super("Duplicate execution: " + resource);
    }

}
