package org.dw.ai.approval.feishu;

import java.time.LocalDateTime;
import java.util.Map;

import org.dw.ai.api.model.ApprovalRequest;
import org.dw.ai.approval.feishu.config.QuickAiFeishuApprovalNotifierProperties;
import org.dw.ai.approval.feishu.model.FeishuApprovalMessagePayload;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FeishuApprovalMessageFactoryTest {

    @Test
    void shouldBuildPostPayload() {
        QuickAiFeishuApprovalNotifierProperties properties = new QuickAiFeishuApprovalNotifierProperties();
        properties.setEnabled(true);
        properties.setMsgType("post");
        properties.setPublicBaseUrl("http://localhost:8080");

        ApprovalRequest request = new ApprovalRequest("f1", "run-1", "wf-1", "审批标题", "审批消息",
                LocalDateTime.of(2026, 4, 3, 22, 0), Map.of());

        FeishuApprovalMessagePayload payload = new FeishuApprovalMessageFactory().create(request, properties);

        assertThat(payload.msg_type()).isEqualTo("post");
        assertThat(payload.content().post()).isNotNull();
        assertThat(payload.content().post().post().get("zh_cn").title()).isEqualTo("收到审批请求");
    }

    @Test
    void shouldBuildTextPayload() {
        QuickAiFeishuApprovalNotifierProperties properties = new QuickAiFeishuApprovalNotifierProperties();
        properties.setEnabled(true);
        properties.setMsgType("text");
        properties.setPublicBaseUrl("http://localhost:8080");

        ApprovalRequest request = new ApprovalRequest("f2", "run-2", "wf-2", "标题", "内容",
                LocalDateTime.of(2026, 4, 3, 22, 30), Map.of());

        FeishuApprovalMessagePayload payload = new FeishuApprovalMessageFactory().create(request, properties);

        assertThat(payload.msg_type()).isEqualTo("text");
        assertThat(payload.content().text()).contains("run-2");
        assertThat(payload.content().text()).contains("/quick-ai/approvals/run-2/approve");
    }

}
