package quick.start.boot.acl.support;

import java.io.Serializable;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.mapstruct.factory.Mappers;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

import quick.start.boot.common.orm.core.RepositoryFactoryManager;
import quick.start.boot.common.orm.core.repository.BaseRepository;
import quick.start.boot.core.struct.BaseDTO;
import quick.start.boot.core.struct.BaseEntity;
import quick.start.boot.core.struct.BaseVO;
import quick.start.boot.core.support.BaseConverter;
import quick.start.boot.core.utils.ClassUtil;

/**
 * 抽象的CRUD服务类
 *
 * @param <Q> 查询请求类型
 * @param <E> 实体类型
 * @param <ID> ID类型
 * @param <D> DTO类型
 * @param <R> VO类型
 * @param <Mapper> 转换器类型
 */
public abstract class AbstractCrudService<Q extends QueryRequest, E extends BaseEntity<E>, ID extends Serializable
        , D extends BaseDTO,R extends BaseVO, Mapper extends BaseConverter<E, D, R>>
    implements CrudService<Q, E, ID, D, R> {

    protected final BaseRepository repository;

    protected final Mapper entityMapper;

    protected final Class<E> entityClass;

    public AbstractCrudService(RepositoryFactoryManager factoryManager) {
        this(factoryManager, null);
    }

    public AbstractCrudService(RepositoryFactoryManager factoryManager, Mapper mapper) {
        this.entityClass = ClassUtil.getActualType(this, AbstractCrudService.class, "T");
        this.repository = factoryManager.createRepository(this.entityClass);
        if (mapper == null) {
            Class<Mapper> mapperC = ClassUtil.getActualType(this, AbstractCrudService.class, "Mapper");
            this.entityMapper = Mappers.getMapper(mapperC);
        } else {
            this.entityMapper = mapper;
        }
    }

    //通用业务方法
    /**
     * 根据ID查询实体
     */
    @Transactional(readOnly = true)
    public R findById(ID id) {
        return (R) repository.findById(id)
            .map(t -> {
                D dto = entityMapper.entityToDto((E) t);
                return entityMapper.dtoToVO(dto);
            })
            .orElse(null);
    }

    /**
     * 创建实体
     */
    @Transactional
    public R create(D dto) {
        E entity = entityMapper.dtoToEntity(dto);
        E savedEntity = (E) repository.save(entity);
        D tmpDto = entityMapper.entityToDto(savedEntity);
        return entityMapper.dtoToVO(tmpDto);
    }

    /**
     * 更新实体
     */
    @Transactional
    public R update(D dto, ID id) {

        Optional<E> optional = this.repository.findById(id);
        if (optional.isEmpty()) {

            throw new RuntimeException("can not find by id:" + id);
        }
        E t = this.entityMapper.dtoToEntity(dto);
        t = this.entityMapper.mergeNoNullVal(optional.get(), t);
        E savedEntity = (E) this.repository.save(t);
        D tmpDto = entityMapper.entityToDto(savedEntity);
        return entityMapper.dtoToVO(tmpDto);
    }

    /**
     * 根据ID删除实体
     */
    @Transactional
    public void deleteById(ID id) {
        repository.deleteById(id);
    }

    /**
     * 批量删除
     */
    @Transactional
    public void deleteByIds(List<ID> ids) {
        repository.deleteByIds(ids);
    }

    /**
     * 分页查询（Spring Data 风格）
     */
    @Transactional(readOnly = true)
    public Page<R> findAll(Pageable pageable) {
        Page<E> entityPage = repository.findAll(pageable);
        return entityPage.map(t -> {
            D tmpDto = entityMapper.entityToDto(t);
            return entityMapper.dtoToVO(tmpDto);
        });
    }

    /**
     * 查询所有实体
     */
    @Transactional(readOnly = true)
    public List<R> findAll() {
        return (List<R>) repository.findAll()
            .stream()
            .map(t -> {
                D tmpDto = entityMapper.entityToDto((E)t);
                return entityMapper.dtoToVO(tmpDto);
            })
            .collect(Collectors.toList());
    }

    /**
     * 排序查询
     */
    @Transactional(readOnly = true)
    public List<R> findAll(Sort sort) {
        return (List<R>) repository.findAll(sort)
            .stream()
            .map(t -> {
                D tmpDto = entityMapper.entityToDto((E)t);
                return entityMapper.dtoToVO(tmpDto);
            })
            .collect(Collectors.toList());
    }

    /**
     * 统计总数
     */
    @Transactional(readOnly = true)
    public long count() {
        return repository.count();
    }

    /**
     * 批量创建
     */
    @Transactional
    public List<R> createBatch(List<D> dtos) {
        List<E> entities = dtos.stream()
            .map(entityMapper::dtoToEntity)
            .collect(Collectors.toList());

        return (List<R>) repository.saveAll(entities)
            .stream()
            .map(t -> {
                D tmpDto = entityMapper.entityToDto((E)t);
                return entityMapper.dtoToVO(tmpDto);
            })
            .collect(Collectors.toList());
    }

    /**
     * 是否存在
     */
    @Transactional(readOnly = true)
    public boolean existsById(ID id) {
        return repository.existsById(id);
    }

    /**
     * 提供便捷的分页构建方法
     */
    protected Pageable buildPageable(int page, int size, Sort sort) {
        return PageRequest.of(page, size, sort);
    }

    /**
     * 提供便捷的分页构建方法（默认排序）
     */
    protected Pageable buildPageable(int page, int size) {
        return PageRequest.of(page, size);
    }

    /**
     * 复杂条件查询 - 支持动态条件构建
     * @param params 查询参数，支持多种操作符如 eq, ne, gt, lt, like 等
     * @return 查询结果列表
     */
    protected List<R> complexQuery(Map<String, Object> params) {

        return (List<R>) repository.complexQueryList(params)
            .stream()
            .map(t -> {
                D tmpDto = entityMapper.entityToDto((E)t);
                return entityMapper.dtoToVO(tmpDto);
            })
            .collect(Collectors.toList());
    }

    /**
     * 复杂条件分页查询 - 支持动态条件构建和分页
     * @param params 查询参数，支持多种操作符如 eq, ne, gt, lt, like 等
     * @return 分页查询结果
     */
    @Transactional(readOnly = true)
    public Page<R> complexQueryPage(Map<String, Object> params) {
        return (Page<R>) repository.complexQueryPage(params)
                .stream()
                .map(t -> {
                    D tmpDto = entityMapper.entityToDto((E)t);
                    return entityMapper.dtoToVO(tmpDto);
                })
                .collect(Collectors.toList());
    }
}