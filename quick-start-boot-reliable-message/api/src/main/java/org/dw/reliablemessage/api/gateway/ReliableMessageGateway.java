package org.dw.reliablemessage.api.gateway;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;

import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.model.ReliableMessageSendResult;

/**
 * 可靠消息发送网关。
 */
public interface ReliableMessageGateway {

    /**
     * 同步发送，使用默认超时时间。
     *
     * @param message 可靠消息
     * @return 发送结果
     */
    ReliableMessageSendResult sendSync(ReliableMessage<?> message);

    /**
     * 按命名发布器同步发送，使用发布器配置中的默认超时时间。
     * <p>
     * 这是面向低心智负担主路径的简化入口；默认实现不支持该能力，
     * 需要 starter 提供带配置解析能力的网关实现。
     *
     * @param publisherName 发布器名称
     * @param messageKey    业务分区键
     * @param payload       业务载荷
     * @return 发送结果
     * @param <T>           业务载荷类型
     */
    default <T> ReliableMessageSendResult sendSync(String publisherName, String messageKey, T payload) {
        throw new UnsupportedOperationException("当前 ReliableMessageGateway 不支持命名发布器发送");
    }

    /**
     * 同步发送，并指定超时时间。
     *
     * @param message 可靠消息
     * @param timeout 超时时间
     * @return 发送结果
     */
    ReliableMessageSendResult sendSync(ReliableMessage<?> message, Duration timeout);

    /**
     * 异步发送。
     *
     * @param message 可靠消息
     * @return 异步结果
     */
    CompletableFuture<ReliableMessageSendResult> sendAsync(ReliableMessage<?> message);

    /**
     * 按命名发布器异步发送。
     * <p>
     * 这是面向低心智负担主路径的简化入口；默认实现不支持该能力，
     * 需要 starter 提供带配置解析能力的网关实现。
     *
     * @param publisherName 发布器名称
     * @param messageKey    业务分区键
     * @param payload       业务载荷
     * @return 异步发送结果
     * @param <T>           业务载荷类型
     */
    default <T> CompletableFuture<ReliableMessageSendResult> sendAsync(String publisherName, String messageKey, T payload) {
        throw new UnsupportedOperationException("当前 ReliableMessageGateway 不支持命名发布器发送");
    }
}
