package org.dw.cache.aop;

import java.time.Duration;

import org.dw.cache.aop.annotation.CacheConfigX;
import org.dw.cache.config.CacheRefreshProperties;
import org.springframework.expression.EvaluationContext;

public class DefaultPolicyResolver {
    private final SpelEvaluator spel;

    public DefaultPolicyResolver(SpelEvaluator spel) {
        this.spel = spel;
    }

    public Duration resolveDefaultLogical(EvaluationContext ctx, CacheConfigX classCfg, CacheRefreshProperties props) {
        return classCfg != null ? spel.evalDuration(ctx, classCfg.defaultLogicalTtl(), props.getDefaultLogicalTtl()) : props.getDefaultLogicalTtl();
    }

    public Duration resolveDefaultCooldown(EvaluationContext ctx, CacheConfigX classCfg, CacheRefreshProperties props) {
        return classCfg != null ? spel.evalDuration(ctx, classCfg.defaultRefreshCooldown(), props.getCooldown()) : props.getCooldown();
    }

    public Duration resolveDefaultTtl(EvaluationContext ctx, CacheConfigX classCfg) {
        return classCfg != null ? spel.evalDuration(ctx, classCfg.defaultTtl(), null) : null;
    }
}
