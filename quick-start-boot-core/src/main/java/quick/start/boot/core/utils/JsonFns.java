package quick.start.boot.core.utils;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import com.fasterxml.jackson.databind.ObjectWriter;

/**
 * <p>Functions .
 *
 * 采用bean注入的形式使用
 *
 * <pre>
 * date         defect       person          comments
 * --------------------------------------------------------------------------------
 * 2025/9/11    ********     Wei Ding    create file.
 * </pre>
 *
 * @author Wei Ding
 * @date 2025/9/11 15:13
 * @copyright 2025, FA Software (Shanghai) Co., Ltd. All Rights Reserved.
 * @since 1.0.0
 */
public final class JsonFns {

    private final ObjectMapper mapper;     // 复用 Spring 注入的全局 Mapper
    private final ObjectWriter writer;
    private final ObjectReader mapReader;
    private final ObjectReader listReader; // List<Object> 的兼容 reader

    public JsonFns(ObjectMapper mapper) {
        this.mapper = Objects.requireNonNull(mapper, "ObjectMapper must not be null");
        this.writer = this.mapper.writer();
        this.mapReader  = this.mapper.readerFor(new TypeReference<Map<String,Object>>() {});
        this.listReader = this.mapper.readerFor(new TypeReference<List<Object>>() {});
    }

    /** 对象 -> JSON（Optional） */
    public Function<Object, Optional<String>> getToJson() {
        return o -> {
            if (o == null) return Optional.empty();
            try {
                return Optional.of(writer.writeValueAsString(o)); // 使用已初始化的 writer
            } catch (JsonProcessingException e) {
                return Optional.empty();
            }
        };
    }

    /** JSON -> Map<String,Object>（Optional，兼容） */
    public Function<String, Optional<Map<String,Object>>> getJsonToMap() {
        return s -> {
            if (s == null || s.isBlank()) return Optional.empty();
            try {
                return Optional.ofNullable(mapReader.readValue(s));
            } catch (Exception e) {
                return Optional.empty();
            }
        };
    }

    /** JSON -> List<Object>（Optional，兼容旧代码） */
    public Function<String, Optional<List<Object>>> getJsonToList() {
        return s -> {
            if (s == null || s.isBlank()) return Optional.empty();
            try {
                return Optional.ofNullable(listReader.readValue(s));
            } catch (Exception e) {
                return Optional.empty();
            }
        };
    }

    // ================== 新增：类型安全的 List<T> 解析 ==================

    /**
     * 解析成 List<T>（简单/常见场景：T 是具体类）
     * 例：Function<String, Optional<List<MyDto>>> f = json.listReaderFor(MyDto.class);
     */
    public <T> Function<String, Optional<List<T>>> listReaderFor(Class<T> elementType) {
        final ObjectReader r = mapper.readerFor(
                mapper.getTypeFactory().constructCollectionType(List.class, elementType)
        );
        return s -> {
            if (s == null || s.isBlank()) return Optional.empty();
            try { return Optional.ofNullable(r.readValue(s)); }
            catch (Exception e) { return Optional.empty(); }
        };
    }

    /**
     * 解析成 List<T>（进阶：用 TypeReference 承载更复杂的 T）
     * 例：new TypeReference<List<MyDto>>() {} 或 List<Map<String,MyDto>> 等更深泛型。
     */
    public <T> Function<String, Optional<List<T>>> listReaderFor(TypeReference<List<T>> typeRef) {
        final ObjectReader r = mapper.readerFor(typeRef);
        return s -> {
            if (s == null || s.isBlank()) return Optional.empty();
            try { return Optional.ofNullable(r.readValue(s)); }
            catch (Exception e) { return Optional.empty(); }
        };
    }

    // ================== 其它便捷 null 兼容方法（可选） ==================

    /** 对象 -> JSON，如果异常或 null 返回 null */
    public String toJsonOrNull(Object o) {
        return getToJson().apply(o).orElse(null);
    }

    /** JSON -> Map<String,Object>，如果异常或空字符串返回空 Map */
    public Map<String,Object> mapOrEmpty(String s) {
        return getJsonToMap().apply(s).orElseGet(Map::of);
    }

    /** JSON -> List<Object>，如果异常或空字符串返回空 List */
    public List<Object> listOrEmpty(String s) {
        return getJsonToList().apply(s).orElseGet(List::of);
    }
}