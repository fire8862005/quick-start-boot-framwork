package org.dw.netty.common.config;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.netty.common.codec.JsonToMessageDecoder;
import org.dw.netty.common.codec.MessageToJsonEncoder;
import org.dw.netty.common.codec.MessageToStringEncoder;
import org.dw.netty.common.codec.StringToMessageDecoder;
import org.dw.netty.common.condition.ConditionalOnNettyProtocol;
import org.dw.netty.common.constant.ProtocolNames;
import org.dw.netty.common.metrics.NettyMetricsRecorder;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.netty.handler.codec.string.StringDecoder;
import io.netty.handler.codec.string.LineEncoder;
import io.netty.handler.codec.string.LineSeparator;
import io.netty.handler.codec.string.StringEncoder;
import io.netty.util.CharsetUtil;

/**
 * Netty编解码器自动配置类
 * <p>
 * 负责按当前协议装配编解码器：
 * - `string`：行帧 + 字符串解码/编码 + Message 映射
 * - `json`：长度字段帧 + JSON 序列化/反序列化
 * 其他协议的编解码器由各自协议定义在 core 层继续补齐。
 */
@Configuration
public class NettyCodecConfiguration {

    /**
     * 创建StringEncoder
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnNettyProtocol(ProtocolNames.STRING)
    public StringEncoder stringEncoder() {
        // 仅负责纯字符串输出，是否补换行由 LineEncoder 再处理。
        return new StringEncoder(CharsetUtil.UTF_8);
    }

    /**
     * 创建按行输出的编码器。
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnNettyProtocol(ProtocolNames.STRING)
    public LineEncoder lineEncoder() {
        // string 协议以换行作为天然分帧边界，因此统一使用 UNIX 换行输出。
        return new LineEncoder(LineSeparator.UNIX, CharsetUtil.UTF_8);
    }

    /**
     * 创建StringDecoder
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnNettyProtocol(ProtocolNames.JSON)
    public StringDecoder stringDecoder() {
        // JSON 协议的上游已经做了长度帧切分，这里只需要做 UTF-8 字符串解码。
        return new StringDecoder(CharsetUtil.UTF_8);
    }

    /**
     * 创建字符串协议专用的字符串解码器。
     */
    @Bean
    @ConditionalOnMissingBean(name = "stringLineDecoder")
    @ConditionalOnNettyProtocol(ProtocolNames.STRING)
    public StringDecoder stringLineDecoder() {
        return new StringDecoder(CharsetUtil.UTF_8);
    }
    
    /**
     * 创建JSON到消息解码器
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnNettyProtocol(ProtocolNames.JSON)
    public JsonToMessageDecoder jsonToMessageDecoder(
            ObjectMapper objectMapper,
            @org.springframework.beans.factory.annotation.Autowired(required = false)
            NettyMetricsRecorder nettyRuntimeMetricsRecorder) {
        // 统一复用全局 ObjectMapper，避免 Netty JSON 链路和 Spring MVC JSON 链路出现两套规则。
        return new JsonToMessageDecoder(objectMapper, nettyRuntimeMetricsRecorder);
    }

    /**
     * 创建消息到JSON编码器
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnNettyProtocol(ProtocolNames.JSON)
    public MessageToJsonEncoder messageToJsonEncoder(ObjectMapper objectMapper) {
        return new MessageToJsonEncoder(objectMapper);
    }
    
    /**
     * 创建消息到字符串编码器
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnNettyProtocol(ProtocolNames.STRING)
    public MessageToStringEncoder messageToStringEncoder(ObjectMapper objectMapper) {
        // 目前 string 协议仍借助 ObjectMapper 做对象到字符串的兜底转换。
        return new MessageToStringEncoder(objectMapper);
    }
    
    /**
     * 创建字符串到消息解码器
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnNettyProtocol(ProtocolNames.STRING)
    public StringToMessageDecoder stringToMessageDecoder(
            @org.springframework.beans.factory.annotation.Autowired(required = false)
            NettyMetricsRecorder nettyRuntimeMetricsRecorder) {
        return new StringToMessageDecoder(nettyRuntimeMetricsRecorder);
    }

} 
