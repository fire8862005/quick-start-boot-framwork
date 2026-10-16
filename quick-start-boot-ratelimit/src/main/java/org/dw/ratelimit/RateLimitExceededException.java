package org.dw.ratelimit;

import quick.start.boot.core.enums.CommonErrorCode;
import quick.start.boot.core.exception.BusinessException;

public class RateLimitExceededException extends BusinessException {

    private final String resource;

    private final RateLimitResult result;

    public RateLimitExceededException(String resource, RateLimitResult result) {
        super(CommonErrorCode.RATE_LIMITED);
        this.resource = resource;
        this.result = result;
    }

    public RateLimitResult getResult() {
        return result;
    }

    public String getResource() {
        return resource;
    }

}
