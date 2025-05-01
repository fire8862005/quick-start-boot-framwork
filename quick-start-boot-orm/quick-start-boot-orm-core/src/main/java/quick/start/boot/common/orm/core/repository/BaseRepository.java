package quick.start.boot.common.orm.core.repository;

import java.io.Serializable;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import quick.start.boot.common.orm.core.utils.ClassUtil;


//基础Repository接口（遵循Spring Data规范）
public interface BaseRepository<T, ID extends Serializable> {

    /**
     * 根据ID查找实体
     * selectById(Serializable id)
     *
     * @param id 实体的ID
     * @return 可选的实体对象
     */
    Optional<T> findById(ID id);

    /**
     * 根据ID集合查找实体列表
     *
     * @param ids 实体的ID集合
     * @return 实体列表
     */
    List<T> findAllById(Collection<ID> ids);

    /**
     * 保存单个实体
     * 对应 insert(T entity)
     *
     * @param entity 要保存的实体对象
     * @param <S>    实体类型
     * @return 保存后的实体对象
     */
    <S extends T> S save(S entity);

    /**
     * 保存实体集合
     *
     * @param entities 要保存的实体对象集合
     * @param <S>      实体类型
     * @return 保存后的实体对象集合
     */
    <S extends T> List<S> saveAll(Collection<S> entities);

    /**
     * 根据ID删除实体
     * 对应 deleteById(Serializable id)
     *
     * @param id 实体的ID
     */
    void deleteById(ID id);

    /**
     * 删除实体集合
     * 对应 deleteById(T entity)
     *
     * @param entities 要删除的实体对象集合
     */
    void deleteAll(Collection<? extends T> entities);

    /**
     * 分页查询所有实体
     *
     * @param pageable 分页参数
     * @return 分页结果
     */
    Page<T> findAll(Pageable pageable);

    /**
     * 排序查询所有实体
     *
     * @param sort 排序参数
     * @return 实体列表
     */
    List<T> findAll(Sort sort);

    /**
     * 查询所有实体
     *
     * @return 实体列表
     */
    List<T> findAll();

    /**
     * 获取实体总数
     *
     * @return 实体总数
     */
    long count();

    /**
     * 根据ID判断实体是否存在
     *
     * @param id 实体的ID
     * @return 是否存在
     */
    boolean existsById(ID id);

    // 通用扩展接口

    /**
     * 根据传入的参数列表，构建查询条件并返回符合条件的实体列表。
     *
     * @param params 查询参数，以键值对的形式存储在Map中
     * @return 符合条件的实体列表
     */
    List<T> list(Map<String, Object> params);

    /**
     * 根据参数列表查询实体总数
     *
     * @param params 参数列表
     * @return 实体总数
     */
    long count(Map<String, Object> params);

    /**
     * 根据ID获取实体
     *
     * @param id 实体的ID
     * @return 实体对象
     */
    T getById(ID id);

    /**
     * 批量保存实体
     *
     * @param entityList 要保存的实体对象集合
     * @param batchSize  批量大小
     * @return 是否保存成功
     */
    boolean saveBatch(Collection<T> entityList, int batchSize);

    /**
     * 根据ID集合删除实体
     *
     * @param idList 实体的ID集合
     * @return 是否删除成功
     */
    boolean deleteByIds(Collection<ID> idList);

    /**
     * 根据参数列表删除实体
     *
     * @param params 参数列表
     * @return 是否删除成功
     */
    boolean remove(Map<String, Object> params);

    /**
     * 复杂查询方法，支持多条件动态查询
     *
     * @param params 查询参数，以键值对形式存储
     * @return 查询结果列表
     */
    List<T> complexQueryByList(Map<String, Object> params);

    /**
     * 复杂查询方法，支持多条件动态查询
     *
     * @param params 查询参数，以键值对形式存储
     * @return 查询结果列表
     */
    Page<T> complexQueryByPage(Map<String, Object> params);

    /**
     * 获取实际的实体类class
     *
     * @return 实体类class
     */
    default Class<T> getEntityClass() {
        // 通过反射获取泛型的实际类型
        return ClassUtil.getActualType(this, BaseRepository.class, "T");
    }
}
