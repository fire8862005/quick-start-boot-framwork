package org.dw.netty.sample.service;

import org.dw.netty.sample.message.ResponseMessage;

/**
 * 示例消息响应投递方案。
 * <p>
 * Sample 业务服务只负责决定响应内容和目标，
 * 由 Netty 处理器或分发服务负责执行最终投递。
 */
public class SampleReplyPlan {

    /**
     * 响应投递目标类型。
     */
    public enum RouteType {
        CURRENT_CONNECTION,
        USERNAME_ALIAS,
        CLIENT_ID_ALIAS
    }

    private final RouteType routeType;
    private final String target;
    private final ResponseMessage responseMessage;

    private SampleReplyPlan(RouteType routeType, String target, ResponseMessage responseMessage) {
        this.routeType = routeType;
        this.target = target;
        this.responseMessage = responseMessage;
    }

    /**
     * 回复到当前连接。
     */
    public static SampleReplyPlan currentConnection(ResponseMessage responseMessage) {
        return new SampleReplyPlan(RouteType.CURRENT_CONNECTION, null, responseMessage);
    }

    /**
     * 回复到示例用户名别名。
     */
    public static SampleReplyPlan usernameAlias(String username, ResponseMessage responseMessage) {
        return new SampleReplyPlan(RouteType.USERNAME_ALIAS, username, responseMessage);
    }

    /**
     * 回复到示例 clientId 别名。
     */
    public static SampleReplyPlan clientAlias(String clientId, ResponseMessage responseMessage) {
        return new SampleReplyPlan(RouteType.CLIENT_ID_ALIAS, clientId, responseMessage);
    }

    public RouteType getRouteType() {
        return routeType;
    }

    public String getTarget() {
        return target;
    }

    public ResponseMessage getResponseMessage() {
        return responseMessage;
    }
}
