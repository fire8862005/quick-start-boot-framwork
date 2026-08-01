package quick.start.boot.core.support;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import com.google.common.collect.ImmutableMap;

import org.springframework.core.Ordered;

public class ChainHandlerContainer<M> extends AbstractBeanContainer<ChainHandler<M>> {

    /**
     * 同一个接口，多个实现类。Map中存放的是按照业务领域划分的映射关系 ，同一个业务key对应多个实现类策略 key-values beanMap
     * Key（自定义）和实现类一对多映射
     */
    protected Map<String, Collection<ChainHandler<M>>> beansMap;

    public ChainHandlerContainer() {
        super();
        this.beansMap = ImmutableMap.of();
    }

    /**
     * 组件执行
     * @param message 消息
     */
    public void perform(String mark, M message) {
        // 排序后，过滤掉不需要执行的节点
        // 分别执行需要执行的节点
        Optional.ofNullable(this.beansMap.get(mark))
            .orElse(new HashSet<>())
            .stream()
            .filter(each -> each.canHandled(message))
            .sorted(Comparator.comparing(Ordered::getOrder))
            .forEach(eachToBeHandled -> eachToBeHandled.handler(message));
    }

    /**
     * 过滤唯一组件执行
     * @param message 消息
     * @throws IllegalStateException 当没有找到满足条件的节点或找到多个满足条件的节点时抛出异常
     */
    public void performExactlyOnce(String mark, M message) {
        // 过滤掉不需要执行的节点
        // 执行需要执行的唯一节点
        var filteredHandlers = Optional.ofNullable(this.beansMap.get(mark))
            .orElse(new HashSet<>())
            .stream()
            .filter(each -> each.canHandled(message))
            .sorted(Comparator.comparing(Ordered::getOrder))
            .toList();
        if (filteredHandlers.isEmpty()) {
            throw new IllegalStateException(
                    "未找到满足条件的处理器节点，mark: " + mark + ", message: " + message.getClass().getSimpleName());
        }
        if (filteredHandlers.size() > 1) {
            throw new IllegalStateException("找到多个满足条件的处理器节点，期望唯一，mark: " + mark + ", message: "
                    + message.getClass().getSimpleName() + ", 匹配的处理器数量: " + filteredHandlers.size());
        }
        filteredHandlers.get(0).handler(message);
    }

    @Override
    public void afterPropertiesSet() {

        Map<String, Collection<ChainHandler<M>>> tmpBeansMap = new ConcurrentHashMap<>();
        super.afterPropertiesSet();
        Collection<ChainHandler<M>> chainHandlers = super.getBeans();
        chainHandlers
            .forEach(bean -> Objects.requireNonNull(tmpBeansMap.computeIfAbsent(bean.mark(), k -> new HashSet<>()))
                .add(bean));
        this.beansMap = ImmutableMap.copyOf(tmpBeansMap);
    }

}
