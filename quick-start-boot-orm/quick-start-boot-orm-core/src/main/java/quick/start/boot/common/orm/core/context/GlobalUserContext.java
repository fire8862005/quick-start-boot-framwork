package quick.start.boot.common.orm.core.context;


import com.alibaba.ttl.TransmittableThreadLocal;

/**
 * <p>
 * GlobalUserContext .
 * <dependency>
 * <groupId>com.alibaba</groupId>
 * <artifactId>transmittable-thread-local</artifactId>
 * <version>2.11.1</version>
 * </dependency>
 * 获取用户上下文很方便，调用GlobalUserContext.getUserContext();
 * 就行了，这里我主要讲一下用户上下文的使用场景。
 * 身份认证：可以将用户的身份认证信息（如用户名、密码、权限等）保存在用户上下文中，在需要进行鉴权的地方进行验证。
 * 用户日志记录：正如《优化接口设计的思路》系列：第三篇—在用户使用系统过程中留下痕迹 的方法三.
 * 防止接口数据越权：举个例子，比如有些业务需要获取当前登录用户的信息、当前登录用户的收藏、当前登录用户的浏览记录，这样的接口总不能在接口上传一个userId吧？真要这样干了，非得给安全骂死。。。
 * 利用用户上下文的话，接口就可以不用传递任何参数获取到当前用户的userId，实现你的需求啦。
 * 跨服务调用：在分布式系统中，可以将用户上下文信息传递给其他服务，以保持用户的一致性和连贯性。
 * 监控统计：可以将用户上下文中的信息用于系统的监控和统计，如请求的处理时间、请求的次数等。
 * 链接：https://juejin.cn/post/7278597227785437195
 * <p>change history:
 *
 * <pre>
 * date         defect       person          comments
 * --------------------------------------------------------------------------------
 * 2024/4/5    ********     Wei Ding    create file.
 * </pre>
 *
 * @author Wei Ding
 * @date 2024/4/5 10:18
 * @copyright 2024, xxx Co., Ltd. All Rights Reserved.
 * @since 1.0.0
 */
public class GlobalUserContext {

    private static final TransmittableThreadLocal<UserContext> USER_HOLDER = new TransmittableThreadLocal<>();

    /**
     * 获取上下文用户信息
     */
    public static UserContext getUserContext() {
        return USER_HOLDER.get();
    }

    /**
     * 设置上下文用户信息
     *
     * @param user 用户信息
     */
    public static void setUserContext(UserContext user) {
        USER_HOLDER.set(user);
    }

    /**
     * 清除上下文用户信息
     */
    public static void clear() {
        USER_HOLDER.remove();
    }
}
