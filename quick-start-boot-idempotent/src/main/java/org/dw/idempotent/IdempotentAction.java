package org.dw.idempotent;

@FunctionalInterface
public interface IdempotentAction<T> {

    T execute() throws Throwable;

}
