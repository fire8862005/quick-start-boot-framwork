package quick.start.boot.json.api.support;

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
 * <p>
 * 公开给其他框架模块复用，避免它们为了做多态注册再反向依赖 `json-core`。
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
                    throw new JsonSubtypeRegistrationException("检测到重复的 JSON 多态名称: " + name
                            + "，existing=" + existingType.getName()
                            + "，incoming=" + namedType.getType().getName());
                }
                namedTypes.add(namedType);
            }
        }

        if (!namedTypes.isEmpty()) {
            objectMapper.registerSubtypes(namedTypes.toArray(NamedType[]::new));
        }
    }
}
