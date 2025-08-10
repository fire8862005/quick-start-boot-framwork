package org.dw.cache.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.Setter;

@Setter
@Getter
@ConfigurationProperties(prefix = "quick.cache.l1")
public class CacheLevel1Properties {
    private boolean enabled = true;
    private int maximumSize = 10000;
    private Duration expireAfterWrite = Duration.ofMinutes(10);

}

