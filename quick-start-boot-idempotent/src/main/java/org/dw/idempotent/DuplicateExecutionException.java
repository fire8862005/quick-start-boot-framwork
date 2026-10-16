package org.dw.idempotent;

import quick.start.boot.core.enums.CommonErrorCode;
import quick.start.boot.core.exception.BusinessException;

public class DuplicateExecutionException extends BusinessException {

    private final String resource;

    public DuplicateExecutionException(String resource) {
        super(CommonErrorCode.DUPLICATE_REQUEST);
        this.resource = resource;
    }

    public String getResource() {
        return resource;
    }

}
