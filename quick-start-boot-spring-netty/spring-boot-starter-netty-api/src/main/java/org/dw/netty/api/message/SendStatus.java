package org.dw.netty.api.message;

/**
 * 消息投递状态。
 */
public enum SendStatus {

    SUCCEEDED, TARGET_NOT_FOUND, REJECTED, FAILED

}
