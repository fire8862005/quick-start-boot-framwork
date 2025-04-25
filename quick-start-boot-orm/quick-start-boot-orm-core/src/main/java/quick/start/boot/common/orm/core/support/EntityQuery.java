package quick.start.boot.common.orm.core.support;

/**
 * 查询构建器入口类
 */
public class EntityQuery {
    /**
     * 使用方法引用的方式构建查询
     */
    public static <T> LambdaQueryBuilder<T> lambda() {
        return new LambdaQueryBuilder<>();
    }

    /**
     * 使用编译期常量的方式构建查询
     */
    public static <T> StaticQueryBuilder<T> ref() {
        return new StaticQueryBuilder<>();
    }
}