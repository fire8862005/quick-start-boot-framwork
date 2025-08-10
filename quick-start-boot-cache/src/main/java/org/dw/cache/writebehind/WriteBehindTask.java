package org.dw.cache.writebehind;

import java.io.Serializable;
import java.time.Duration;

import lombok.Getter;

@Getter
public class WriteBehindTask implements Serializable {
    private String key;
    private Op op;
    private byte[] payload; // serialized value for PUT
    private Long ttlMillis; // for PUT

    public static WriteBehindTask put(String key, byte[] payload, Duration ttl) {
        WriteBehindTask t = new WriteBehindTask();
        t.key = key;
        t.op = Op.PUT;
        t.payload = payload;
        t.ttlMillis = ttl == null ? null : ttl.toMillis();
        return t;
    }

    public static WriteBehindTask evict(String key) {
        WriteBehindTask t = new WriteBehindTask();
        t.key = key;
        t.op = Op.EVICT;
        return t;
    }

    public enum Op {PUT, EVICT}

}

