package quick.start.boot.acl.support;


import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;


public interface CrudService<Q extends QueryRequest, T, ID, D, R> {

    R findById(ID id);

    /**
     * 创建实体
     */
    R create(D dto);

    /**
     * 更新实体
     */
    R update(D dto, ID id);

    /**
     * 根据ID删除实体
     */
    void deleteById(ID id);

    /**
     * 批量删除
     */
    void deleteByIds(List<ID> ids);

    /**
     * 分页查询（Spring Data 风格）
     */
    Page<R> findAll(Pageable pageable);


    /**
     * 查询所有实体
     */
    List<R> findAll();

    /**
     * 排序查询
     */
    List<R> findAll(Sort sort);

    /**
     * 统计总数
     */
    long count();

    /**
     * 批量创建
     */
    List<R> createBatch(List<D> dtos);

    /**
     * 是否存在
     */
    boolean existsById(ID id);

}
