package org.dw.netty.common.handle.in;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.dw.netty.common.handle.AbstractTraceContextHandler;

import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;

@ChannelHandler.Sharable
public class StringTraceIdExtractor extends AbstractTraceContextHandler {

    @Override
    protected String extractOrCreateTrace(ChannelHandlerContext ctx, Object msg) {
        if (msg instanceof String) {
            // 尝试所有方式提取
            String traceId = extractFromKV((String) msg);
            if (traceId == null)
                traceId = extractFromPrefix((String) msg);

            if (traceId != null && !traceId.isEmpty()) {
                return traceId;
            }
        }
        // 无法提取 → 新链路（仅适用于入口服务！）
        return super.generateNewTraceId();
    }

    private String extractFromKV(String text) {
        // 支持 & 分隔 or 空格分隔的 trace_id=xxx
        Pattern p = Pattern.compile("(?:^|[^a-zA-Z0-9])trace_id[:=]([^\\s&\"']+)");
        Matcher m = p.matcher(text);
        if (m.find()) {
            return m.group(1).trim();
        }
        return null;
    }

    private String extractFromPrefix(String text) {
        if (text.startsWith("[") && text.length() > 34) {
            int end = text.indexOf(']', 1);
            if (end > 1 && end <= 35) { // 32位 trace_id + [] ≈ 34
                String candidate = text.substring(1, end);
                if (candidate.matches("[0-9a-f]{32}")) {
                    return candidate;
                }
            }
        }
        return null;
    }

}