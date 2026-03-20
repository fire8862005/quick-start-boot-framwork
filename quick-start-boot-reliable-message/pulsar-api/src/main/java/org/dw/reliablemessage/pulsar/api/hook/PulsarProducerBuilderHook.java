package org.dw.reliablemessage.pulsar.api.hook;

/**
 * Pulsar producer builder Hook 设计契约。
 * <p>
 * 这是未来 Pulsar transport 的受控 Hook 入口，本轮仅保留设计接口。
 */
@FunctionalInterface
public interface PulsarProducerBuilderHook {

    /**
     * 定制 Pulsar producer builder。
     *
     * @param builderAccess builder 访问接口
     */
    void customize(PulsarProducerBuilderAccess builderAccess);
}
