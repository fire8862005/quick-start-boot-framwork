package org.dw.cache.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.Setter;

@Setter
@Getter
@ConfigurationProperties(prefix = "quick.cache.l2")
public class CacheLevel2Properties {
    private boolean enabled = true;
    private Duration defaultTtl = Duration.ofMinutes(30);

}

