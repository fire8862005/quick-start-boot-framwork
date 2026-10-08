package org.dw.ratelimit;

public class RateLimitExceededException extends RuntimeException {

    private final RateLimitResult result;

    public RateLimitExceededException(String resource, RateLimitResult result) {
        super("Rate limit exceeded: " + resource);
        this.result = result;
    }

    public RateLimitResult getResult() {
        return result;
    }

}
