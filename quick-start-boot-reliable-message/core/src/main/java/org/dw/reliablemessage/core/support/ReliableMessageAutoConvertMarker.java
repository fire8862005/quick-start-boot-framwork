package org.dw.reliablemessage.core.support;

import org.dw.quickstart.boot.codegen.annotation.AutoConvert;
import org.dw.reliablemessage.api.model.ReliableMessage;

/**
 * 触发可靠消息 MapStruct mapper 生成。
 * <p>
 * 运行时代码统一依赖生成 mapper 做同类型消息拷贝，再在业务流程中覆盖需要标准化的字段，避免重复维护字段搬运清单。
 */
@AutoConvert(source = ReliableMessage.class, target = ReliableMessage.class)
final class ReliableMessageAutoConvertMarker {

    private ReliableMessageAutoConvertMarker() {
    }

}
