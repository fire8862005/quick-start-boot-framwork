package org.dw.netty.api.message;

/**
 * 单目标消息投递结果。
 *
 * @param target 目标标识
 * @param targetType 目标类型
 * @param route 实际投递路径
 * @param status 投递状态
 * @param failureMessage 失败原因，成功时为 {@code null}
 */
public record SendResult(String target, SendTargetType targetType, SendRoute route, SendStatus status,
        String failureMessage) {

    public boolean successful() {
        return status == SendStatus.SUCCEEDED;
    }

    public static SendResult succeeded(String target, SendTargetType targetType, SendRoute route) {
        return new SendResult(target, targetType, route, SendStatus.SUCCEEDED, null);
    }

    public static SendResult failed(String target, SendTargetType targetType, SendRoute route, SendStatus status,
            String failureMessage) {
        return new SendResult(target, targetType, route, status, failureMessage);
    }

}
