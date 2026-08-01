package org.dw.netty.api.message;

import com.fasterxml.jackson.annotation.JsonTypeName;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 标准字符串消息。
 * <p>
 * string 协议把纯文本帧映射为该类型，业务侧也可以直接发送该类型作为文本响应。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@JsonTypeName("stringMessage")
public class StringMessage extends AbstractMessage {

    /**
     * 字符串消息内容。
     */
    private String content;

    public StringMessage(String content) {
        this.content = content;
    }

}
