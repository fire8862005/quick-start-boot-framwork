package org.dw.reliablemessage.api.listener;

import org.dw.reliablemessage.api.model.ReliableMessage;

/**
 * 可靠消息处理器。
 * <p>
 * 实现该接口的 Bean 会被框架当成消费监听器 Bean。
 * 默认 Spring 单例 Bean 在运行时可能被多个消费线程或业务线程并发调用，
 * 因此实现类必须按“可重入、线程安全”来编写。
 * <p>
 * 推荐实现方式：
 * <ul>
 *     <li>处理器本身尽量保持无状态；</li>
 *     <li>每条消息相关的中间变量只放在方法局部变量中；</li>
 *     <li>共享状态优先放到数据库、Redis 或线程安全组件，而不是普通成员变量。</li>
 * </ul>
 * 不推荐在处理器成员字段中维护非线程安全的计数器、{@code HashMap}、{@code ArrayList}、
 * {@code StringBuilder} 或“凑满再提交”的内存批次状态；如果确实需要保留内存状态，
 * 需要由业务自行保证并发安全。
 *
 * @param <T> 业务载荷类型
 */
@FunctionalInterface
public interface ReliableMessageHandler<T> {

    /**
     * 处理一条可靠消息。
     * <p>
     * 调用方不会为实现类额外加串行锁；如果实现类是默认单例 Bean，
     * 则该方法可能在同一实例上被并发调用。
     *
     * @param message 可靠消息
     * @throws Exception 处理异常
     */
    void handle(ReliableMessage<T> message) throws Exception;
}
