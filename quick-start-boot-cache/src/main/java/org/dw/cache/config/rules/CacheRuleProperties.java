package org.dw.cache.config.rules;

import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "quick.cache.rules")
public class CacheRuleProperties {
    /**
     * 规则列表。可按 namespace/entity 维度覆盖默认策略。
     */
    private List<CacheRule> items = new ArrayList<>();

    public List<CacheRule> getItems() {
        return items;
    }

    public void setItems(List<CacheRule> items) {
        this.items = items;
    }
}

