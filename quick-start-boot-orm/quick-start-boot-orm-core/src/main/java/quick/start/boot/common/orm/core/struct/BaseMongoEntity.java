package quick.start.boot.common.orm.core.struct;

import quick.start.boot.common.orm.core.annotation.OrmStrategy;
import quick.start.boot.common.orm.core.enums.OrmType;

/**
 * <p>BaseJpaEntity .
 *
 * <p>change history:
 *
 * <pre>
 * date         defect       person          comments
 * --------------------------------------------------------------------------------
 * 2025/1/1    ********     Wei Ding    create file.
 * </pre>
 *
 * @author Wei Ding
 * @date 2025/1/1 18:22
 * @copyright 2025, FA Software (Shanghai) Co., Ltd. All Rights Reserved.
 * @since 1.0.0
 */
@OrmStrategy(value = OrmType.MONGO_DB)
public class BaseMongoEntity {
}
