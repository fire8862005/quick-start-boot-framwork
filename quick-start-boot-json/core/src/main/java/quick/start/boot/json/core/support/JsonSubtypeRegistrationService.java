package quick.start.boot.json.core.support;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.jsontype.NamedType;

import quick.start.boot.json.api.exception.JsonSubtypeRegistrationException;
import quick.start.boot.json.api.spi.JsonSubtypeRegistrar;

/**
 * JSON 多态子类型注册执行器。
 */
public class JsonSubtypeRegistrationService {

    /**
     * 将全部扩展点声明的多态子类型注册到目标 mapper。
     *
     * @param objectMapper 目标 mapper
     * @param registrars 扩展点列表
     */
    public void register(ObjectMapper objectMapper, Collection<JsonSubtypeRegistrar> registrars) {
        Objects.requireNonNull(objectMapper, "ObjectMapper must not be null");
        if (registrars == null || registrars.isEmpty()) {
            return;
        }

        Map<String, Class<?>> ownerByName = new LinkedHashMap<>();
        List<NamedType> namedTypes = new ArrayList<>();
        for (JsonSubtypeRegistrar registrar : registrars) {
            if (registrar == null || registrar.getNamedTypes() == null) {
                continue;
            }
            for (NamedType namedType : registrar.getNamedTypes()) {
                if (namedType == null || namedType.getType() == null) {
                    continue;
                }
                String name = namedType.getName();
                if (name == null || name.isBlank()) {
                    throw new JsonSubtypeRegistrationException("发现未声明名称的 JSON 多态子类型: "
                            + namedType.getType().getName());
                }
                Class<?> existingType = ownerByName.putIfAbsent(name, namedType.getType());
                if (existingType != null && !existingType.equals(namedType.getType())) {
                    // Jackson 允许用名称做多态分发，因此名称冲突时必须及早失败，
                    // 否则运行时会出现“反序列化到哪个子类完全不确定”的问题。
                    throw new JsonSubtypeRegistrationException("检测到重复的 JSON 多态名称: " + name
                            + "，existing=" + existingType.getName()
                            + "，incoming=" + namedType.getType().getName());
                }
                namedTypes.add(namedType);
            }
        }

        if (!namedTypes.isEmpty()) {
            // 一次性批量注册，避免多个扩展点各自直接操作 ObjectMapper 造成顺序不透明。
            objectMapper.registerSubtypes(namedTypes.toArray(NamedType[]::new));
        }
    }
}
