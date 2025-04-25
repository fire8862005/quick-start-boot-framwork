package quick.start.boot.common.orm.core.factory;

import java.io.Serializable;

import quick.start.boot.common.orm.core.enums.OrmType;
import quick.start.boot.common.orm.core.repository.BaseRepository;


// 创建Repository工厂接口
public interface RepositoryFactory {
    <T, ID extends Serializable> BaseRepository<T, ID> getRepository(Class<T> entityClass);

    OrmType getType();
}
