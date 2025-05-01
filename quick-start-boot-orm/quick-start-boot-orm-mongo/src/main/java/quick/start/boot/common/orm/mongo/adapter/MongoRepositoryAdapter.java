package quick.start.boot.common.orm.mongo.adapter;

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
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.mapping.MongoPersistentEntity;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.repository.query.MongoEntityInformation;
import org.springframework.data.mongodb.repository.support.MappingMongoEntityInformation;
import org.springframework.data.mongodb.repository.support.SimpleMongoRepository;
import org.springframework.util.Assert;

import quick.start.boot.common.orm.core.repository.BaseRepository;
import quick.start.boot.common.orm.core.support.QueryCondition;


public class MongoRepositoryAdapter<T, ID extends Serializable> implements BaseRepository<T, ID> {

    private final SimpleMongoRepository<T, ID> mongoRepository;
    private final MongoOperations mongoOperations;
    private final Class<T> domainClass;

    /**
     * 构造一个新的 MongoRepositoryAdapter 实例。
     *
     * @param domainClass     实体类类型
     * @param mongoOperations MongoDB 操作接口
     */
    @SuppressWarnings("unchecked")
    public MongoRepositoryAdapter(Class<T> domainClass, MongoOperations mongoOperations) {
        Assert.notNull(domainClass, "Domain class must not be null");
        Assert.notNull(mongoOperations, "MongoOperations must not be null");

        this.domainClass = domainClass;
        this.mongoOperations = mongoOperations;

        // 创建 MongoEntityInformation
        MongoPersistentEntity<?> persistentEntity = mongoOperations.getConverter()
                .getMappingContext()
                .getRequiredPersistentEntity(domainClass);
        MongoEntityInformation<T, ID> entityInformation =
                new MappingMongoEntityInformation<>((MongoPersistentEntity<T>) persistentEntity);

        this.mongoRepository = new SimpleMongoRepository<>(entityInformation, mongoOperations);
    }

    @Override
    public boolean saveBatch(Collection<T> entityList, int batchSize) {
        List<T> batch = new ArrayList<>(batchSize);
        for (T entity : entityList) {
            batch.add(entity);
            if (batch.size() >= batchSize) {
                mongoRepository.saveAll(batch);
                batch.clear();
            }
        }
        if (!batch.isEmpty()) {
            mongoRepository.saveAll(batch);
        }
        return true;
    }

    @Override
    public void deleteById(ID id) {
        mongoRepository.deleteById(id);
    }

    @Override
    public void deleteAll(Collection<? extends T> entities) {
        mongoRepository.deleteAll(entities);
    }

    @Override
    public boolean deleteByIds(Collection<ID> idList) {
        mongoRepository.deleteAllById(idList);
        return true;
    }

    @Override
    public boolean remove(Map<String, Object> params) {
        Query query = buildQuery(params);
        mongoOperations.remove(query, domainClass);
        return true;
    }

    @Override
    public Optional<T> findById(ID id) {
        return mongoRepository.findById(id);
    }

    @Override
    public List<T> findAllById(Collection<ID> ids) {
        return mongoRepository.findAllById(ids);
    }

    @Override
    public <S extends T> S save(S entity) {
        return mongoRepository.save(entity);
    }

    @Override
    public <S extends T> List<S> saveAll(Collection<S> entities) {
        return mongoRepository.saveAll(entities);
    }

    @Override
    public T getById(ID id) {
        return mongoRepository.findById(id).orElseThrow(() -> new RuntimeException("Entity not found"));
    }

    @Override
    public Page<T> findAll(Pageable pageable) {
        return mongoRepository.findAll(pageable);
    }

    @Override
    public List<T> findAll(Sort sort) {
        return mongoRepository.findAll(sort);
    }

    @Override
    public List<T> findAll() {
        return mongoRepository.findAll();
    }

    @Override
    public List<T> list(Map<String, Object> params) {
        Query query = buildQuery(params);
        return mongoOperations.find(query, domainClass);
    }

    @Override
    public long count() {
        return mongoRepository.count();
    }

    @Override
    public long count(Map<String, Object> params) {
        Query query = buildQuery(params);
        return mongoOperations.count(query, domainClass);
    }

    @Override
    public boolean existsById(ID id) {
        return mongoRepository.existsById(id);
    }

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
        Query query = buildQuery(params, needTotalCount);
        return mongoOperations.find(query, domainClass);
    }

    private Query buildQuery(Map<String, Object> params) {
        Query query = new Query();

        params.forEach((key, value) -> {
            if (!isSpecialParameter(key) && value instanceof QueryCondition condition) {
                query.addCriteria(Objects.requireNonNull(buildCriteria(key, condition)));
            }
        });

        applySorting(query, params);
        applyPagination(query, params);
        return query;
    }

    private Query buildQuery(Map<String, Object> params, boolean needTotalCount) {
        Query query = new Query();

        params.forEach((key, value) -> {
            if (!isSpecialParameter(key) && value instanceof QueryCondition condition) {
                query.addCriteria(Objects.requireNonNull(buildCriteria(key, condition)));
            }
        });

        applySorting(query, params);
        if (!needTotalCount) {
            applyPagination(query, params);
        }
        return query;
    }

    private boolean isSpecialParameter(String key) {
        return key.matches("^(sortBy|sortAsc|pageNumber|pageSize)$");
    }

    private Criteria buildCriteria(String key, QueryCondition condition) {
        Object value = condition.getValue();
        return switch (condition.getMatchType()) {
            case EQUAL -> Criteria.where(key).is(value);
            case LIKE -> Criteria.where(key).regex(value.toString(), "i");
            case STARTS_WITH -> Criteria.where(key).regex("^" + value.toString(), "i");
            case ENDS_WITH -> Criteria.where(key).regex(value.toString() + "$", "i");
            case IN -> Criteria.where(key).in(value);
            case RANGE -> buildRangeCriteria(key, value);
            case GT -> Criteria.where(key).gt(value);
            case GTE -> Criteria.where(key).gte(value);
            case LT -> Criteria.where(key).lt(value);
            case LTE -> Criteria.where(key).lte(value);
            case NOT_EQUAL -> Criteria.where(key).ne(value);
            default -> null;
        };
    }

    private Criteria buildRangeCriteria(String key, Object value) {
        if (!(value instanceof QueryCondition.RangeValue<?> range)) {
            return null;
        }

        Criteria criteria = Criteria.where(key);
        if (range.getMin() != null) {
            criteria.gte(range.getMin());
        }
        if (range.getMax() != null) {
            criteria.lte(range.getMax());
        }
        return criteria;
    }

    private void applySorting(Query query, Map<String, Object> params) {
        Optional.ofNullable(params.get("sortBy"))
                .map(String.class::cast)
                .ifPresent(sortBy -> {
                    boolean isAscending = Optional.ofNullable(params.get("sortAsc"))
                            .map(Object::toString)
                            .map(Boolean::parseBoolean)
                            .orElse(true);
                    query.with(Sort.by(isAscending ? Sort.Direction.ASC : Sort.Direction.DESC, sortBy));
                });
    }

    private void applyPagination(Query query, Map<String, Object> params) {
        if (params.containsKey("pageNumber") && params.containsKey("pageSize")) {
            int pageNumber = (int) params.get("pageNumber");
            int pageSize = (int) params.get("pageSize");
            query.skip((long) (pageNumber - 1) * pageSize).limit(pageSize);
        }
    }
}
