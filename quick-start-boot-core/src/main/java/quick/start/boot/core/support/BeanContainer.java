package quick.start.boot.core.support;

import java.util.Collection;

public interface BeanContainer<T> {

    T getBean(String name);

    Collection<T> getBeans();

    boolean containsBean(String name);

}
