package org.dw.ai.approval.dingtalk;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.dw.ai.api.model.ApprovalRequest;
import org.dw.ai.approval.dingtalk.config.QuickAiDingtalkApprovalNotifierProperties;
import org.dw.ai.approval.dingtalk.model.DingtalkApprovalMessagePayload;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DingtalkApprovalMessageFactoryTest {

    @Test
    void shouldBuildMarkdownPayload() {
        QuickAiDingtalkApprovalNotifierProperties properties = new QuickAiDingtalkApprovalNotifierProperties();
        properties.setEnabled(true);
        properties.setMsgType("markdown");
        properties.setPublicBaseUrl("http://localhost:8080");

        ApprovalRequest request = new ApprovalRequest("d1", "run-1", "wf-1", "审批标题", "审批消息",
                LocalDateTime.of(2026, 4, 3, 22, 40), Map.of());

        DingtalkApprovalMessagePayload payload = new DingtalkApprovalMessageFactory().create(request, properties);

        assertThat(payload.msgtype()).isEqualTo("markdown");
        assertThat(payload.markdown()).isNotNull();
        assertThat(payload.markdown().text()).contains("审批通过");
    }

    @Test
    void shouldBuildTextPayload() {
        QuickAiDingtalkApprovalNotifierProperties properties = new QuickAiDingtalkApprovalNotifierProperties();
        properties.setEnabled(true);
        properties.setMsgType("text");
        properties.setPublicBaseUrl("http://localhost:8080");
        properties.setAtMobiles(List.of("13800000000"));
        properties.setAtUserIds(List.of("manager1"));
        properties.setAtAll(false);

        ApprovalRequest request = new ApprovalRequest("d2", "run-2", "wf-2", "标题", "内容",
                LocalDateTime.of(2026, 4, 3, 22, 50), Map.of());

        DingtalkApprovalMessagePayload payload = new DingtalkApprovalMessageFactory().create(request, properties);

        assertThat(payload.msgtype()).isEqualTo("text");
        assertThat(payload.text()).isNotNull();
        assertThat(payload.text().content()).contains("run-2");
        assertThat(payload.at().atMobiles()).containsExactly("13800000000");
        assertThat(payload.at().atUserIds()).containsExactly("manager1");
    }

}
