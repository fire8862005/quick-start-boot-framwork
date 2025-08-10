package org.dw.cache.core;

import java.io.Serializable;

import lombok.Getter;
import lombok.Setter;

@Setter
@Getter
public class LogicalEntry<T> implements Serializable {
    private T value;
    private long logicalExpireAtMillis;
    private long lastRefreshAtMillis;
    private long cooldownMillis;

    public LogicalEntry() {
    }

    public LogicalEntry(T value, long logicalExpireAtMillis, long lastRefreshAtMillis, long cooldownMillis) {
        this.value = value;
        this.logicalExpireAtMillis = logicalExpireAtMillis;
        this.lastRefreshAtMillis = lastRefreshAtMillis;
        this.cooldownMillis = cooldownMillis;
    }

    public boolean isLogicallyExpired(long now) {
        return logicalExpireAtMillis > 0 && now >= logicalExpireAtMillis;
    }

    public boolean cooldownSatisfied(long now) {
        return now - lastRefreshAtMillis >= cooldownMillis;
    }
}

