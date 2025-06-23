package org.dw.netty.common.message;

import com.fasterxml.jackson.annotation.JsonTypeName;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 用于承载纯字符串负载的标准消息实现。
 * <p>
 * 在使用基于字符串的协议（例如，{@code StringOverDelimiterConfigurator}）时，
 * 入站的 {@code StringToMessageDecoder} 会将解码后的字符串封装到这个对象中，
 * 以便后续的 {@code MessageDispatcherHandler} 可以统一处理。
 * <p>
 * 同样，当业务代码需要发送一个纯字符串响应时，也应该创建此类的实例。
 * 出站的 {@code MessageToStringEncoder} 会处理此消息，提取其字符串内容进行编码。
 *
 * @author praying
 * @date 2024/03/22
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@JsonTypeName("stringMessage")
public class StringMessage extends AbstractMessage {

    /**
     * 字符串消息的内容
     */
    private String content;

    public StringMessage(String content) {
        this.content = content;
    }
} 