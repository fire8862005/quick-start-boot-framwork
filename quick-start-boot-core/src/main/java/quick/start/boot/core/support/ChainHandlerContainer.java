package quick.start.boot.core.support;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

import com.google.common.collect.ImmutableMap;

import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;


@Component
public class ChainHandlerContainer<M> extends AbstractBeanContainer<ChainHandler<M>> {


    /**
     * 同一个接口，多个实现类。Map中存放的是按照业务领域划分的映射关系
     *，同一个业务key对应多个实现类策略
     * key-values beanMap
     * Key（自定义）和实现类一对多映射
     */
    protected Map<String, Collection<ChainHandler<M>>> beansMap;

    public ChainHandlerContainer() {
        super();
        this.beansMap = ImmutableMap.of();
    }

    /**
     * 责任链组件执行
     *
     * @param message 消息
     */
    public void perform(String mark, M message) {
        //排序后，过滤掉不需要执行的责任链节点
        // 分别执行需要执行的责任链节点
        this.beansMap.get(mark).stream()
                .filter(each -> each.canHandled(message))
                .sorted(Comparator.comparing(Ordered::getOrder))
                .forEach(eachToBeHandled -> eachToBeHandled.handler(message));
    }

    @Override
    public void afterPropertiesSet() {

        Map<String, Collection<ChainHandler<M>>> tmpBeansMap =new ConcurrentHashMap<>();
        super.afterPropertiesSet();
        Collection<ChainHandler<M>> chainHandlers = super.getBeans();
        chainHandlers.forEach(bean -> Objects.requireNonNull(tmpBeansMap.computeIfAbsent(bean.mark(), k ->new HashSet<>())).add(bean));
        this.beansMap = ImmutableMap.copyOf(tmpBeansMap);
    }
}
