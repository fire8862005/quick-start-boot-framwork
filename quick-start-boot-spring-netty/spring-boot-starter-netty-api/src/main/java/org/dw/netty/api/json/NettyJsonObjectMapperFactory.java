package org.dw.netty.api.json;

import java.util.List;

import com.fasterxml.jackson.databind.ObjectMapper;

import quick.start.boot.json.api.support.JsonObjectMapperFactory;
import quick.start.boot.json.api.support.JsonMapperSettings;

/**
 * Netty JSON ObjectMapper 工厂。
 * <p>
 * 主要用于样例、基准与非 Spring 场景下快速构造一份与框架主链路尽量一致的 mapper。
 */
public final class NettyJsonObjectMapperFactory {

    private NettyJsonObjectMapperFactory() {
    }

    /**
     * 使用默认 JSON 运行时规则创建 mapper。
     *
     * @return 默认 mapper
     */
    public static ObjectMapper createDefaultMapper() {
        JsonMapperSettings settings = new JsonMapperSettings();
        return JsonObjectMapperFactory.createMapper(settings, List.of());
    }
}
