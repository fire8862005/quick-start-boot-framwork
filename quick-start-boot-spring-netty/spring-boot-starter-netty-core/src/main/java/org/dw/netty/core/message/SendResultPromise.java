package org.dw.netty.core.message;

import io.netty.channel.Channel;
import io.netty.channel.DefaultChannelPromise;

/**
 * 记录框架出站链是否主动拒绝消息，避免把“拦截器已处理”误报为实际写入成功。
 */
public final class SendResultPromise extends DefaultChannelPromise {

    private volatile String rejectionReason;

    public SendResultPromise(Channel channel) {
        super(channel);
    }

    public void reject(String reason) {
        this.rejectionReason = reason;
        setSuccess();
    }

    public boolean rejected() {
        return rejectionReason != null;
    }

    public String rejectionReason() {
        return rejectionReason;
    }

}
