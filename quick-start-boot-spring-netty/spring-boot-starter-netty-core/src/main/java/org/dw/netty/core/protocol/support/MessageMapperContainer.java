package org.dw.netty.core.protocol.support;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import com.google.common.collect.ImmutableMap;
import com.google.protobuf.GeneratedMessageV3;

import org.dw.netty.common.message.Message;
import org.springframework.core.Ordered;

import quick.start.boot.core.support.AbstractBeanContainer;


public class MessageMapperContainer<R extends GeneratedMessageV3, S extends Message>
        extends AbstractBeanContainer<ProtobufMessageMapper<R,S>> {

    /**
     * 同一个接口，多个实现类。Map中存放的是按照业务领域划分的映射关系
     *，同一个业务key对应多个实现类策略
     * key-values beanMap
     * Key（自定义）和实现类一对多映射
     */
    protected Map<String, Collection<ProtobufMessageMapper<R,S>>> beansMap;

    public MessageMapperContainer() {
        super();
        this.beansMap = ImmutableMap.of();
    }

    /**
     * 过滤唯一组件执行
     *
     * @param message 消息
     * @throws IllegalStateException 当没有找到满足条件的节点或找到多个满足条件的节点时抛出异常
     */
    public S performExactlyOnce(String mark, R message) {
        //过滤掉不需要执行的节点
        // 执行需要执行的唯一节点
        var filteredMappers = Optional.ofNullable(this.beansMap.get(mark)).orElse(new HashSet<>()).stream()
                .filter(each -> each.match(message))
                .sorted(Comparator.comparing(Ordered::getOrder))
                .toList();
        if (filteredMappers.isEmpty()) {
            throw new IllegalStateException("未找到满足条件的处理器节点，mark: " + mark +
                    ", message: " + message.getClass().getSimpleName());
        }
        if (filteredMappers.size() > 1) {
            throw new IllegalStateException("找到多个满足条件的处理器节点，期望唯一，mark: " + mark + ", message: "
                    + message.getClass().getSimpleName() + ", 匹配的处理器数量: " + filteredMappers.size());
        }
        return filteredMappers.get(0).map(message);
    }

    @Override
    public void afterPropertiesSet() {

        Map<String, Collection<ProtobufMessageMapper<R,S>>> tmpBeansMap =new ConcurrentHashMap<>();
        super.afterPropertiesSet();
        Collection<ProtobufMessageMapper<R,S>> mappers = super.getBeans();
        mappers.forEach(bean -> Objects.requireNonNull(tmpBeansMap
                .computeIfAbsent(bean.mark(), k ->new HashSet<>())).add(bean));
        this.beansMap = ImmutableMap.copyOf(tmpBeansMap);
    }
}
