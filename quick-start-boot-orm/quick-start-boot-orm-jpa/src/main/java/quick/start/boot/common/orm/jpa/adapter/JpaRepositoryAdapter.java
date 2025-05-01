package quick.start.boot.common.orm.jpa.adapter;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.support.SimpleJpaRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import quick.start.boot.common.orm.core.repository.BaseRepository;
import quick.start.boot.common.orm.core.support.QueryCondition;


public class JpaRepositoryAdapter<T, ID extends Serializable> implements BaseRepository<T, ID> {

    private final SimpleJpaRepository<T, ID> jpaRepository;
    private final EntityManager entityManager;

    /**
     * 构造函数，用于初始化JpaRepositoryAdapter实例。
     *
     * @param domainClass   实体类
     * @param entityManager 实体管理器
     */
    public JpaRepositoryAdapter(Class<T> domainClass, EntityManager entityManager) {
        this.entityManager = entityManager;
        // 直接创建 SimpleJpaRepository 实例
        this.jpaRepository = new SimpleJpaRepository<>(domainClass, this.entityManager);
    }

    @Override
    public void deleteById(ID id) {
        jpaRepository.deleteById(id);
    }

    @Override
    public void deleteAll(Collection<? extends T> entities) {
        jpaRepository.deleteAll(entities);
    }

    @Override
    public boolean deleteByIds(Collection<ID> idList) {
        jpaRepository.deleteAllById(idList);
        return true;
    }

    @Override
    public boolean remove(Map<String, Object> params) {
        Specification<T> spec = buildSpecification(params);
        return jpaRepository.delete(spec) >= 0;
    }


    @Override
    public Optional<T> findById(ID id) {
        return jpaRepository.findById(id);
    }

    @Override
    public List<T> findAllById(Collection<ID> ids) {
        return jpaRepository.findAllById(ids);
    }

    @Override
    public <S extends T> S save(S entity) {
        return jpaRepository.save(entity);
    }

    @Override
    public <S extends T> List<S> saveAll(Collection<S> entities) {
        return jpaRepository.saveAll(entities);
    }

    @Override
    public T getById(ID id) {
        return jpaRepository.findById(id).orElseThrow(() -> new RuntimeException("Entity not found"));
    }

    @Override
    public Page<T> findAll(Pageable pageable) {
        return jpaRepository.findAll(pageable);
    }

    @Override
    public List<T> findAll(Sort sort) {
        return jpaRepository.findAll(sort);
    }

    @Override
    public List<T> findAll() {
        return jpaRepository.findAll();
    }

    @Override
    public List<T> list(Map<String, Object> params) {
        Specification<T> spec = buildSpecification(params);
        return jpaRepository.findAll(spec);
    }

    @Override
    public long count() {
        return jpaRepository.count();
    }

    @Override
    public long count(Map<String, Object> params) {
        Specification<T> spec = buildSpecification(params);
        return jpaRepository.count(spec);
    }

    @Override
    public boolean existsById(ID id) {
        return jpaRepository.existsById(id);
    }

    @Override
    public boolean saveBatch(Collection<T> entityList, int batchSize) {
        // 创建一个列表用于存储批量数据
        List<T> batch = new ArrayList<>(batchSize);
        // 遍历传入的实体列表
        for (T entity : entityList) {
            // 将实体添加到批量列表中
            batch.add(entity);
            // 如果批量列表中的实体数量达到批量大小
            if (batch.size() >= batchSize) {
                // 保存批量列表中的实体
                jpaRepository.saveAll(batch);
                // 清空批量列表
                batch.clear();
            }
        }
        // 如果批量列表中还有未保存的实体
        if (!batch.isEmpty()) {
            // 保存剩余的实体
            jpaRepository.saveAll(batch);
        }
        // 返回保存成功
        return true;
    }

    // 复杂查询方法，支持多条件动态查询
    @Override
    public Page<T> complexQueryByPage(Map<String, Object> params) {
        if (!params.containsKey("pageNumber") || !params.containsKey("pageSize")) {
            throw new RuntimeException("分页参数设置错误。");
        }
        int pageNumber = (int) params.get("pageNumber");
        int pageSize = (int) params.get("pageSize");
        List<T> content = this.complexQuery(params, false);

        // 2. 执行计数查询
        long total = this.complexQuery(params, true).size();
        return new PageImpl<>(content, PageRequest.of(pageNumber - 1, pageSize), total);
    }

    @Override
    public List<T> complexQueryByList(Map<String, Object> params) {
        if (params.containsKey("pageNumber") || params.containsKey("pageSize")) {
            throw new RuntimeException("分页参数设置错误。");
        }

        // 返回查询结果列表
        return this.complexQuery(params, true);
    }

    private List<T> complexQuery(Map<String, Object> params, boolean needTotalCount) {
        // 获取CriteriaBuilder实例
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        // 创建CriteriaQuery实例
        CriteriaQuery<T> query = cb.createQuery(getEntityClass());
        // 获取查询的根实体
        Root<T> root = query.from(getEntityClass());

        // 构建查询条件并应用查询参数
        PredicateBuilder predicateBuilder = new PredicateBuilder(cb, root);
        // 过滤掉特殊参数，构建查询条件
        Predicate[] predicates = params.entrySet().stream()
                .filter(entry -> !isSpecialParameter(entry.getKey()))
                .map(entry -> buildPredicate(predicateBuilder, entry.getKey(), entry.getValue()))
                .filter(Objects::nonNull)
                .toArray(Predicate[]::new);

        // 应用查询条件
        query.where(predicates);
        // 应用排序
        applySorting(query, root, cb, params);

        // 创建TypedQuery实例
        TypedQuery<T> typedQuery = entityManager.createQuery(query);
        // 应用分页
        if (!needTotalCount) {
            applyPagination(typedQuery, params);
        }
        // 返回查询结果列表
        return typedQuery.getResultList();
    }

    /**
     * 构建一个谓词（Predicate）对象。
     *
     * @param builder 谓词构建器
     * @param key     键
     * @param value   值
     * @return 如果值是QueryCondition类型，则返回构建的谓词，否则返回null
     */
    private Predicate buildPredicate(PredicateBuilder builder, String key, Object value) {
        return value instanceof QueryCondition condition ?
                builder.buildConditionPredicate(key, condition) : null;
    }

    /**
     * 根据给定的参数对查询进行排序。
     *
     * @param query  查询对象
     * @param root   查询的根对象
     * @param cb     CriteriaBuilder对象，用于构建查询条件
     * @param params 包含排序参数的Map，包括sortBy和sortAsc
     */
    private void applySorting(CriteriaQuery<T> query, Root<T> root, CriteriaBuilder cb, Map<String, Object> params) {
        Optional.ofNullable(params.get("sortBy"))
                .map(String.class::cast)
                .ifPresent(sortBy -> {
                    boolean isAscending = Optional.ofNullable(params.get("sortAsc"))
                            .map(Object::toString)
                            .map(Boolean::parseBoolean)
                            .orElse(true);
                    query.orderBy(isAscending ? cb.asc(root.get(sortBy)) : cb.desc(root.get(sortBy)));
                });
    }

    private void applyPagination(TypedQuery<T> query, Map<String, Object> params) {
        if (params.containsKey("pageNumber") && params.containsKey("pageSize")) {
            int pageNumber = (int) params.get("pageNumber");
            int pageSize = (int) params.get("pageSize");
            query.setFirstResult((pageNumber - 1) * pageSize);
            query.setMaxResults(pageSize);
        }
    }

    /**
     * 根据给定的条件映射构建 Specifications。
     *
     * @param params 包含查询条件的键值对映射
     * @return 构建的 Specifications 对象
     */
    private Specification<T> buildSpecification(Map<String, Object> params) {
        return (root, query, cb) -> {
            PredicateBuilder predicateBuilder = new PredicateBuilder(cb, root);
            Predicate[] predicates = params.entrySet().stream()
                    .filter(entry -> !isSpecialParameter(entry.getKey()))
                    .map(entry -> buildPredicate(predicateBuilder, entry.getKey(), entry.getValue()))
                    .filter(Objects::nonNull)
                    .toArray(Predicate[]::new);

            return cb.and(predicates);
        };
    }

    /**
     * 判断给定的键是否为特殊参数
     *
     * @param key 要判断的键
     * @return 如果键是 "sortBy"、"sortAsc"、"pageNumber" 或 "pageSize" 之一，则返回 true，否则返回 false
     */
    private boolean isSpecialParameter(String key) {
        return key.matches("^(sortBy|sortAsc|pageNumber|pageSize)$");
    }

    private record PredicateBuilder(CriteriaBuilder cb, Root<?> root) {

        /**
         * 构建条件谓词
         *
         * @param key       字段名
         * @param condition 查询条件
         * @return 谓词
         */
        Predicate buildConditionPredicate(String key, QueryCondition condition) {
            Object value = condition.getValue();
            Path<?> path = root.get(key);

            return switch (condition.getMatchType()) {
                case EQUAL -> cb.equal(path, value);
                case LIKE -> cb.like(path.as(String.class), "%" + value + "%");
                case STARTS_WITH -> cb.like(path.as(String.class), value + "%");
                case ENDS_WITH -> cb.like(path.as(String.class), "%" + value);
                case IN -> value instanceof Collection<?> ? path.in((Collection<?>) value) : null;
                case RANGE -> buildRangePredicate(key, value);
                case GT -> cb.greaterThan(path.as(Comparable.class), (Comparable) value);
                case GTE -> cb.greaterThanOrEqualTo(path.as(Comparable.class), (Comparable) value);
                case LT -> cb.lessThan(path.as(Comparable.class), (Comparable) value);
                case LTE -> cb.lessThanOrEqualTo(path.as(Comparable.class), (Comparable) value);
                case NOT_EQUAL -> cb.notEqual(path, value);
                default -> null;
            };
        }

        @SuppressWarnings("unchecked")
        /**
         * 构建范围查询谓词
         *
         * @param key 字段名
         * @param value 查询条件
         * @return 谓词
         */
        private Predicate buildRangePredicate(String key, Object value) {
            // 检查value是否为QueryCondition.RangeValue的实例
            if (!(value instanceof QueryCondition.RangeValue<?> range)) {
                return null;
            }

            // 获取字段路径
            Path<Comparable> path = root.get(key);
            List<Predicate> rangePredicates = new ArrayList<>();

            // 添加最小值谓词
            if (range.getMin() != null) {
                rangePredicates.add(cb.greaterThanOrEqualTo(path, (Comparable) range.getMin()));
            }
            // 添加最大值谓词
            if (range.getMax() != null) {
                rangePredicates.add(cb.lessThanOrEqualTo(path, (Comparable) range.getMax()));
            }

            // 返回范围谓词
            return cb.and(rangePredicates.toArray(new Predicate[0]));
        }
    }
}
