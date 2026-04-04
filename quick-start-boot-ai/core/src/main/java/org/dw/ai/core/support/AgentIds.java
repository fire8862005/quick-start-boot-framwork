package org.dw.ai.core.support;

import java.util.UUID;

/**
 * AI 骨架内部统一 id 生成器。
 */
public final class AgentIds {

    private AgentIds() {
    }

    public static String newId() {
        return UUID.randomUUID().toString().replace("-", "");
    }

}
