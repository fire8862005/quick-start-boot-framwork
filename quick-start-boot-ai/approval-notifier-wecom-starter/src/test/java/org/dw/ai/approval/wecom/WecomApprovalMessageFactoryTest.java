package org.dw.ai.approval.wecom;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.dw.ai.api.model.ApprovalRequest;
import org.dw.ai.approval.wecom.config.QuickAiWecomApprovalNotifierProperties;
import org.dw.ai.approval.wecom.model.WecomApprovalMessagePayload;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class WecomApprovalMessageFactoryTest {

    @Test
    void shouldBuildMarkdownPayload() {
        QuickAiWecomApprovalNotifierProperties properties = new QuickAiWecomApprovalNotifierProperties();
        properties.setEnabled(true);
        properties.setMsgType("markdown");
        properties.setPublicBaseUrl("http://localhost:8080");

        ApprovalRequest request = new ApprovalRequest("a1", "run-1", "wf-1", "审批标题", "审批消息",
                LocalDateTime.of(2026, 4, 3, 21, 0), Map.of());

        WecomApprovalMessagePayload payload = new WecomApprovalMessageFactory().create(request, properties);

        assertThat(payload.msgtype()).isEqualTo("markdown");
        assertThat(payload.markdown()).isNotNull();
        assertThat(payload.markdown().content()).contains("审批标题");
        assertThat(payload.markdown().content()).contains("/quick-ai/approvals/run-1/approve");
    }

    @Test
    void shouldBuildTextPayload() {
        QuickAiWecomApprovalNotifierProperties properties = new QuickAiWecomApprovalNotifierProperties();
        properties.setEnabled(true);
        properties.setMsgType("text");
        properties.setPublicBaseUrl("http://localhost:8080");
        properties.setMentionedList(List.of("zhangsan"));
        properties.setMentionedMobileList(List.of("13800000000"));

        ApprovalRequest request = new ApprovalRequest("a2", "run-2", "wf-2", "标题", "内容",
                LocalDateTime.of(2026, 4, 3, 21, 30), Map.of());

        WecomApprovalMessagePayload payload = new WecomApprovalMessageFactory().create(request, properties);

        assertThat(payload.msgtype()).isEqualTo("text");
        assertThat(payload.text()).isNotNull();
        assertThat(payload.text().content()).contains("run-2");
        assertThat(payload.text().mentioned_list()).containsExactly("zhangsan");
        assertThat(payload.text().mentioned_mobile_list()).containsExactly("13800000000");
    }

}
