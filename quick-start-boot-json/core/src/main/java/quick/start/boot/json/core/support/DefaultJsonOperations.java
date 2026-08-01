package quick.start.boot.json.core.support;

import java.io.IOException;
import java.util.Objects;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import com.fasterxml.jackson.databind.ObjectWriter;

import quick.start.boot.json.api.JsonOperations;
import quick.start.boot.json.api.exception.JsonConvertException;
import quick.start.boot.json.api.exception.JsonDeserializeException;
import quick.start.boot.json.api.exception.JsonSerializeException;

/**
 * 默认 JSON 能力实现。
 * <p>
 * 这里统一把 Jackson 抛出的底层异常包装成模块自己的异常模型， 这样上层调用方只需要理解
 * `JsonSerializeException`、`JsonDeserializeException` 和 `JsonConvertException`
 * 等统一语义，而不必直接耦合 Jackson 异常层次。
 */
public class DefaultJsonOperations implements JsonOperations {

    private final ObjectMapper mapper;

    private final ObjectWriter writer;

    public DefaultJsonOperations(ObjectMapper mapper) {
        this.mapper = Objects.requireNonNull(mapper, "ObjectMapper must not be null");
        // ObjectWriter 是线程安全的，可复用来减少重复构建写出器的开销。
        this.writer = this.mapper.writer();
    }

    @Override
    public String toJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return writer.writeValueAsString(value);
        }
        catch (Exception exception) {
            throw new JsonSerializeException("对象序列化为 JSON 字符串失败", exception);
        }
    }

    @Override
    public byte[] toBytes(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return writer.writeValueAsBytes(value);
        }
        catch (Exception exception) {
            throw new JsonSerializeException("对象序列化为 JSON 字节数组失败", exception);
        }
    }

    @Override
    public <T> T fromJson(String content, Class<T> type) {
        if (content == null || content.isBlank()) {
            // 统一约定：空内容按“没有值”处理，而不是强行抛反序列化异常。
            return null;
        }
        try {
            return mapper.readValue(content, type);
        }
        catch (IOException exception) {
            throw new JsonDeserializeException("JSON 字符串反序列化失败", exception);
        }
    }

    @Override
    public <T> T fromJson(String content, TypeReference<T> typeReference) {
        if (content == null || content.isBlank()) {
            return null;
        }
        try {
            return readerFor(typeReference).readValue(content);
        }
        catch (IOException exception) {
            throw new JsonDeserializeException("JSON 字符串反序列化复杂泛型失败", exception);
        }
    }

    @Override
    public <T> T fromBytes(byte[] bytes, Class<T> type) {
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        try {
            return mapper.readValue(bytes, type);
        }
        catch (IOException exception) {
            throw new JsonDeserializeException("JSON 字节数组反序列化失败", exception);
        }
    }

    @Override
    public <T> T fromBytes(byte[] bytes, TypeReference<T> typeReference) {
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        try {
            return readerFor(typeReference).readValue(bytes);
        }
        catch (IOException exception) {
            throw new JsonDeserializeException("JSON 字节数组反序列化复杂泛型失败", exception);
        }
    }

    @Override
    public <T> T convert(Object source, Class<T> type) {
        if (source == null) {
            return null;
        }
        try {
            return mapper.convertValue(source, type);
        }
        catch (IllegalArgumentException exception) {
            throw new JsonConvertException("对象转换失败", exception);
        }
    }

    @Override
    public <T> T convert(Object source, TypeReference<T> typeReference) {
        if (source == null) {
            return null;
        }
        try {
            JavaType javaType = mapper.getTypeFactory().constructType(typeReference);
            return mapper.convertValue(source, javaType);
        }
        catch (IllegalArgumentException exception) {
            throw new JsonConvertException("对象转换复杂泛型失败", exception);
        }
    }

    @Override
    public JsonNode readTree(String content) {
        if (content == null || content.isBlank()) {
            return null;
        }
        try {
            return mapper.readTree(content);
        }
        catch (IOException exception) {
            throw new JsonDeserializeException("读取 JSON 树模型失败", exception);
        }
    }

    @Override
    public <T> T copy(T source, Class<T> type) {
        if (source == null) {
            return null;
        }
        // 深拷贝直接复用当前模块自己的序列化规则，
        // 避免业务方手动 clone 后绕过统一 JSON 配置。
        return fromBytes(toBytes(source), type);
    }

    @Override
    public <T> T copy(T source, TypeReference<T> typeReference) {
        if (source == null) {
            return null;
        }
        return fromBytes(toBytes(source), typeReference);
    }

    @Override
    public ObjectMapper rawMapper() {
        return mapper;
    }

    private <T> ObjectReader readerFor(TypeReference<T> typeReference) {
        // 复杂泛型统一转成 JavaType 后再创建 reader，避免每个入口重复写类型工厂逻辑。
        return mapper.readerFor(mapper.getTypeFactory().constructType(typeReference));
    }

}
