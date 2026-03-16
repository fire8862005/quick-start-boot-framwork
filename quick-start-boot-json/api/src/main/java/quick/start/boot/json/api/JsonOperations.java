package quick.start.boot.json.api;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * JSON 统一能力入口。
 * <p>
 * 框架内所有需要 JSON 序列化、反序列化、对象转换、树模型读取与深拷贝的场景，
 * 均应通过该接口完成，避免重复创建 {@link ObjectMapper} 或使用分散的静态工具类。
 */
public interface JsonOperations {

    /**
     * 将对象序列化为 JSON 字符串。
     *
     * @param value 待序列化对象
     * @return JSON 字符串，入参为 {@code null} 时返回 {@code null}
     */
    String toJson(Object value);

    /**
     * 将对象序列化为 JSON 字节数组。
     *
     * @param value 待序列化对象
     * @return JSON 字节数组，入参为 {@code null} 时返回 {@code null}
     */
    byte[] toBytes(Object value);

    /**
     * 将 JSON 字符串反序列化为指定类型对象。
     *
     * @param content JSON 字符串
     * @param type 目标类型
     * @param <T> 目标泛型
     * @return 目标对象，入参为空时返回 {@code null}
     */
    <T> T fromJson(String content, Class<T> type);

    /**
     * 将 JSON 字符串反序列化为复杂泛型对象。
     *
     * @param content JSON 字符串
     * @param typeReference 泛型类型引用
     * @param <T> 目标泛型
     * @return 目标对象，入参为空时返回 {@code null}
     */
    <T> T fromJson(String content, TypeReference<T> typeReference);

    /**
     * 将 JSON 字节数组反序列化为指定类型对象。
     *
     * @param bytes JSON 字节数组
     * @param type 目标类型
     * @param <T> 目标泛型
     * @return 目标对象，入参为空时返回 {@code null}
     */
    <T> T fromBytes(byte[] bytes, Class<T> type);

    /**
     * 将 JSON 字节数组反序列化为复杂泛型对象。
     *
     * @param bytes JSON 字节数组
     * @param typeReference 泛型类型引用
     * @param <T> 目标泛型
     * @return 目标对象，入参为空时返回 {@code null}
     */
    <T> T fromBytes(byte[] bytes, TypeReference<T> typeReference);

    /**
     * 将对象转换为指定类型。
     *
     * @param source 源对象
     * @param type 目标类型
     * @param <T> 目标泛型
     * @return 转换结果，入参为 {@code null} 时返回 {@code null}
     */
    <T> T convert(Object source, Class<T> type);

    /**
     * 将对象转换为复杂泛型。
     *
     * @param source 源对象
     * @param typeReference 泛型类型引用
     * @param <T> 目标泛型
     * @return 转换结果，入参为 {@code null} 时返回 {@code null}
     */
    <T> T convert(Object source, TypeReference<T> typeReference);

    /**
     * 将 JSON 字符串读取为树模型。
     *
     * @param content JSON 字符串
     * @return 树模型，入参为空时返回 {@code null}
     */
    JsonNode readTree(String content);

    /**
     * 基于 JSON 轮转完成深拷贝。
     *
     * @param source 源对象
     * @param type 目标类型
     * @param <T> 目标泛型
     * @return 深拷贝结果，入参为 {@code null} 时返回 {@code null}
     */
    <T> T copy(T source, Class<T> type);

    /**
     * 基于 JSON 轮转完成复杂泛型深拷贝。
     *
     * @param source 源对象
     * @param typeReference 泛型类型引用
     * @param <T> 目标泛型
     * @return 深拷贝结果，入参为 {@code null} 时返回 {@code null}
     */
    <T> T copy(T source, TypeReference<T> typeReference);

    /**
     * 返回底层复用的 {@link ObjectMapper}。
     *
     * @return 当前统一的 ObjectMapper
     */
    ObjectMapper rawMapper();
}
