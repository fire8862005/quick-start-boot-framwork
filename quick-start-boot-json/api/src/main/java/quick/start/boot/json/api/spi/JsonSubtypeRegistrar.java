package quick.start.boot.json.api.spi;

import java.util.Collection;

import com.fasterxml.jackson.databind.jsontype.NamedType;

/**
 * JSON 多态子类型注册扩展点。
 * <p>
 * 上层模块可以通过声明该接口 Bean 的方式，将自身的多态类型显式注册到统一
 * {@code ObjectMapper}，避免在 JSON 基础设施层硬编码业务扫描逻辑。
 */
public interface JsonSubtypeRegistrar {

    /**
     * 返回当前扩展点要注册的所有命名子类型。
     *
     * @return 待注册子类型集合
     */
    Collection<NamedType> getNamedTypes();
}
