package org.dw.cache.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.Setter;

@Setter
@Getter
@ConfigurationProperties(prefix = "quick.cache.write")
public class CacheWriteProperties {
    private Strategy strategy = Strategy.THROUGH;
    private Duration behindInterval = Duration.ofSeconds(1);
    private int behindBatch = 100;
    public enum Strategy {THROUGH, BEHIND}

}

