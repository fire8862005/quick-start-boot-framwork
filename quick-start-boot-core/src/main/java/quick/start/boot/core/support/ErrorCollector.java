package quick.start.boot.core.support;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 通用的错误收集器，支持按任意键（K）分类收集错误信息。
 *
 * @param <K> 错误上下文的标识类型，如 ProcessId, ProductId,UserId, String 等
 */
public class ErrorCollector<K> {

    private final Map<K, List<String>> errors = new ConcurrentHashMap<>();

    /**
     * 添加错误到指定的上下文键
     */
    public void addError(K key, String error) {
        if (key == null || error == null) {
            throw new IllegalArgumentException("Key and error must not be null");
        }
        errors.computeIfAbsent(key, k -> new ArrayList<>()).add(error);
    }

    /**
     * 获取指定上下文的所有错误
     */
    public List<String> getErrors(K key) {
        return errors.getOrDefault(key, Collections.emptyList());
    }

    /**
     * 判断是否有任何错误
     */
    public boolean hasErrors() {
        return !errors.isEmpty() && errors.values().stream().anyMatch(list -> !list.isEmpty());
    }

    /**
     * 获取所有错误的字符串表示（按键排序）
     *
     * @param keyToString 用于将键 K 转换为字符串的函数（例如 ObjectIdentifier::getValue）
     * @return 格式化的错误字符串
     */
    public String getAllErrorsAsString(Function<K, String> keyToString) {
        if (!hasErrors()) {
            return "";
        }

        return errors.entrySet().stream()
                .filter(entry -> !entry.getValue().isEmpty())
                .sorted(Map.Entry.comparingByKey(Comparator.comparing(keyToString)))
                .map(entry -> {
                    String keyStr = keyToString.apply(entry.getKey());
                    String errorsStr = String.join(" ", entry.getValue());
                    return "Key: " + keyStr + " - Errors: " + errorsStr;
                })
                .collect(Collectors.joining(" "));
    }

    /**
     * 清空所有错误
     */
    public void clear() {
        errors.clear();
    }

}
