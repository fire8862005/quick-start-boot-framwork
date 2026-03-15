package org.dw.netty.api.json;

import java.util.List;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.netty.common.json.NettyMessageJsonSubtypeRegistrar;
import org.dw.netty.common.support.NettyProperties;

import quick.start.boot.json.core.support.JsonObjectMapperFactory;
import quick.start.boot.json.core.support.JsonMapperSettings;

/**
 * Netty JSON ObjectMapper 工厂。
 * <p>
 * 主要用于样例、基准与非 Spring 场景下快速构造一份与框架主链路尽量一致的 mapper。
 */
public final class NettyJsonObjectMapperFactory {

    private NettyJsonObjectMapperFactory() {
    }

    /**
     * 使用默认 Netty 配置创建 mapper。
     *
     * @return 默认 mapper
     */
    public static ObjectMapper createDefaultMapper() {
        return createDefaultMapper(new NettyProperties());
    }

    /**
     * 使用指定 Netty 配置创建 mapper。
     *
     * @param nettyProperties Netty 配置
     * @return 默认 mapper
     */
    public static ObjectMapper createDefaultMapper(NettyProperties nettyProperties) {
        JsonMapperSettings settings = new JsonMapperSettings();
        return JsonObjectMapperFactory.createMapper(
                settings,
                List.of(new NettyMessageJsonSubtypeRegistrar(nettyProperties)));
    }
}
