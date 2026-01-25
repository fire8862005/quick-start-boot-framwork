package quick.start.boot.acl.support;

import java.io.Serializable;

import cn.zhxu.bs.BeanSearcher;
import quick.start.boot.common.orm.core.RepositoryFactoryManager;
import quick.start.boot.core.struct.BaseDTO;
import quick.start.boot.core.struct.BaseEntity;
import quick.start.boot.core.struct.BaseVO;
import quick.start.boot.core.support.BaseConverter;

/**
 * 抽象的CRUD服务类,为关系型数据库引入BeanSearcher，在非事务性方法内的动态复杂查询使用BeanSearcher进行查询
 *
 * @param <Q> 查询请求类型
 * @param <E> 实体类型
 * @param <ID> ID类型
 * @param <D> DTO类型
 * @param <R> VO类型
 * @param <Mapper> 转换器类型
 */
public abstract class AbstractJpaCrudService<Q extends QueryRequest, E extends BaseEntity<E>, ID extends Serializable
        , D extends BaseDTO,R extends BaseVO, Mapper extends BaseConverter<E, D, R>>
    extends AbstractCrudService<Q, E, ID, D, R,Mapper> {

    protected final BeanSearcher beanSearcher;

    public AbstractJpaCrudService(RepositoryFactoryManager factoryManager, BeanSearcher beanSearcher) {
        super(factoryManager);
        this.beanSearcher = beanSearcher;
    }

    public AbstractJpaCrudService(RepositoryFactoryManager factoryManager, Mapper mapper, BeanSearcher beanSearcher) {
        super(factoryManager, mapper);
        this.beanSearcher = beanSearcher;
    }
}