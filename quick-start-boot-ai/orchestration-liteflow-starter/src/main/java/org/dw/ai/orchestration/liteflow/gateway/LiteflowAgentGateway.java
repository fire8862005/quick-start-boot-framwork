package org.dw.ai.orchestration.liteflow.gateway;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.dw.ai.api.gateway.AgentGateway;
import org.dw.ai.api.model.AgentRunRelationRecord;
import org.dw.ai.api.model.AgentRequest;
import org.dw.ai.api.model.AgentResponse;
import org.dw.ai.api.model.AgentRunStatus;
import org.dw.ai.api.model.AgentRunView;
import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.model.AgentStreamEventType;
import org.dw.ai.api.model.AgentStreamPayloadType;
import org.dw.ai.api.model.InterruptType;
import org.dw.ai.api.model.ResumeCommand;
import org.dw.ai.api.port.AgentStreamPublisher;
import org.dw.ai.core.runtime.AgentStreamEventPublisherSupport;
import org.dw.ai.core.runtime.AgentRuntimeService;
import org.dw.ai.core.support.AgentIds;
import org.dw.ai.orchestration.liteflow.AgentFlowContext;
import org.dw.ai.orchestration.liteflow.AgentInterruptException;
import org.dw.ai.orchestration.liteflow.runtime.WaitingChildParentStateLoader;

import com.yomahub.liteflow.core.FlowExecutor;
import com.yomahub.liteflow.flow.LiteflowResponse;

/**
 * 基于 LiteFlow 的 Agent 网关。
 */
public class LiteflowAgentGateway implements AgentGateway {

    private final FlowExecutor flowExecutor;

    private final AgentRuntimeService agentRuntimeService;

    private final WaitingChildParentStateLoader waitingChildParentStateLoader;

    private final AgentStreamPublisher agentStreamPublisher;

    /**
     * 只为仍处于 WAITING_CHILD 的 parent run 保留当前等待组，避免历史 group 常驻内存。
     */
    private final Map<String, String> activeWaitingChildGroupsByParent = new ConcurrentHashMap<>();

    public LiteflowAgentGateway(FlowExecutor flowExecutor,
                                AgentRuntimeService agentRuntimeService,
                                WaitingChildParentStateLoader waitingChildParentStateLoader,
                                AgentStreamPublisher agentStreamPublisher) {
        this.flowExecutor = flowExecutor;
        this.agentRuntimeService = agentRuntimeService;
        this.waitingChildParentStateLoader = waitingChildParentStateLoader;
        this.agentStreamPublisher = agentStreamPublisher;
    }

    @Override
    public AgentResponse start(AgentRequest request) {
        AgentState state = this.agentRuntimeService.initializeState(request);
        this.agentRuntimeService.createRun(state);
        AgentResponse response = execute(state);
        cascadeParentContinuationIfNeeded(response.runId(), response);
        return response;
    }

    @Override
    public AgentResponse resume(String runId, ResumeCommand command) {
        AgentState state = this.agentRuntimeService.restoreState(runId, command);
        AgentResponse response = execute(state);
        cascadeParentContinuationIfNeeded(runId, response);
        return response;
    }

    @Override
    public org.dw.ai.api.model.AgentRunView getRun(String runId) {
        return this.agentRuntimeService.getRunView(runId);
    }

    @Override
    public org.dw.ai.api.model.AgentRunTreeView getRunTree(String runId) {
        return this.agentRuntimeService.getRunTree(runId);
    }

    private AgentResponse execute(AgentState state) {
        LiteflowResponse response = this.flowExecutor.execute2Resp(state.getWorkflowId(), state, AgentFlowContext.class);
        AgentFlowContext flowContext = response.getContextBean(AgentFlowContext.class);
        AgentState latestState = flowContext != null && flowContext.getState() != null ? flowContext.getState() : state;
        if (response.isSuccess()) {
            this.agentRuntimeService.complete(latestState);
            AgentResponse finalResponse = this.agentRuntimeService.toResponse(latestState.getRunId());
            // SSE 的 final_message 只认 MESSAGE_COMPLETED，为避免“后续节点失败但 SSE 已发 final_message”，必须在全链路成功后再发布。
            publishMessageCompleted(latestState, finalResponse);
            return finalResponse;
        }
        Exception cause = response.getCause();
        if (cause instanceof AgentInterruptException interruptException) {
            if (interruptException.getInterruptType() == InterruptType.APPROVAL) {
                latestState.awaitApproval(interruptException.getApprovalRequest());
            }
            else {
                // child interrupt 等非审批中断不应挂审批态，避免 run 误显示为 WAITING_APPROVAL。
                latestState.clearPendingApproval();
            }
            this.agentRuntimeService.interrupt(latestState, interruptException.getInterruptType(), interruptException.getMessage());
            this.agentRuntimeService.saveCheckpoint(latestState);
            return this.agentRuntimeService.toResponse(latestState.getRunId());
        }
        String errorMessage = cause == null ? response.getMessage() : cause.getMessage();
        this.agentRuntimeService.fail(latestState, errorMessage);
        this.agentRuntimeService.saveCheckpoint(latestState);
        return this.agentRuntimeService.toResponse(latestState.getRunId());
    }

    /**
     * child run 完成后，若它的父 run 正停在 WAITING_CHILD，则在网关内部继续推进父链路。
     *
     * <p>
     * 这里不改变 public resume 的输入语义，外部仍然只恢复目标 run；
     * parent continuation 只是在 child 已完成这个事实落定之后，由编排层做的一次内部续跑。
     */
    private void cascadeParentContinuationIfNeeded(String completedRunId, AgentResponse completedResponse) {
        if (completedRunId == null || completedRunId.isBlank() || completedResponse == null) {
            return;
        }
        AgentRunStatus childStatus = completedResponse.status();
        if (childStatus != AgentRunStatus.COMPLETED && childStatus != AgentRunStatus.FAILED) {
            return;
        }
        AgentRunRelationRecord relationRecord = this.agentRuntimeService.findRunRelation(completedRunId)
                .orElse(null);
        if (relationRecord == null) {
            return;
        }
        AgentRunView parentRunView = this.agentRuntimeService.getRunView(relationRecord.parentRunId());
        if (parentRunView.status() != AgentRunStatus.WAITING_CHILD) {
            this.activeWaitingChildGroupsByParent.remove(relationRecord.parentRunId());
            return;
        }
        List<String> waitingChildRunIds = normalizeWaitingChildRunIds(parentRunView.waitingChildRunIds());
        if (waitingChildRunIds.isEmpty() || !waitingChildRunIds.contains(completedRunId)) {
            return;
        }
        String parentRunId = relationRecord.parentRunId();
        String continuationKey = buildContinuationKey(parentRunId, waitingChildRunIds);
        if (childStatus == AgentRunStatus.FAILED) {
            if (!tryAcquireWaitingChildGroup(parentRunId, continuationKey)) {
                return;
            }
            try {
                failParentWaitingChild(parentRunId, completedRunId, completedResponse.errorMessage());
            }
            finally {
                releaseWaitingChildGroupIfAdvanced(parentRunId, continuationKey);
            }
            AgentResponse parentFailureResponse = this.agentRuntimeService.toResponse(parentRunId);
            cascadeParentContinuationIfNeeded(parentRunId, parentFailureResponse);
            return;
        }
        if (!areWaitingChildrenCompleted(waitingChildRunIds)) {
            return;
        }
        if (!tryAcquireWaitingChildGroup(parentRunId, continuationKey)) {
            return;
        }
        try {
            AgentState parentState = this.waitingChildParentStateLoader.restore(
                    parentRunId,
                    completedRunId);
            AgentResponse parentResponse = execute(parentState);
            cascadeParentContinuationIfNeeded(parentResponse.runId(), parentResponse);
        }
        finally {
            releaseWaitingChildGroupIfAdvanced(parentRunId, continuationKey);
        }
    }

    private void failParentWaitingChild(String parentRunId, String childRunId, String errorMessage) {
        if (parentRunId == null) {
            return;
        }
        AgentState parentState = this.waitingChildParentStateLoader.restore(parentRunId, childRunId);
        String resolvedMessage = errorMessage;
        if (resolvedMessage == null || resolvedMessage.isBlank()) {
            resolvedMessage = "child run failed: " + childRunId;
        }
        this.agentRuntimeService.fail(parentState, resolvedMessage);
        this.agentRuntimeService.saveCheckpoint(parentState);
    }

    private boolean areWaitingChildrenCompleted(List<String> childRunIds) {
        if (childRunIds == null || childRunIds.isEmpty()) {
            return false;
        }
        for (String childRunId : childRunIds) {
            AgentRunView childView = this.agentRuntimeService.getRunView(childRunId);
            if (childView == null || childView.status() != AgentRunStatus.COMPLETED) {
                return false;
            }
        }
        return true;
    }

    private static List<String> normalizeWaitingChildRunIds(List<String> waitingChildRunIds) {
        if (waitingChildRunIds == null || waitingChildRunIds.isEmpty()) {
            return List.of();
        }
        return waitingChildRunIds.stream()
                .filter(runId -> runId != null && !runId.isBlank())
                .distinct()
                .sorted()
                .toList();
    }

    private static String buildContinuationKey(String parentRunId, List<String> waitingChildRunIds) {
        return parentRunId + "::" + String.join(",", normalizeWaitingChildRunIds(waitingChildRunIds));
    }

    private boolean tryAcquireWaitingChildGroup(String parentRunId, String continuationKey) {
        while (true) {
            String existingKey = this.activeWaitingChildGroupsByParent.putIfAbsent(parentRunId, continuationKey);
            if (existingKey == null) {
                return true;
            }
            if (continuationKey.equals(existingKey)) {
                return false;
            }
            if (this.activeWaitingChildGroupsByParent.replace(parentRunId, existingKey, continuationKey)) {
                return true;
            }
        }
    }

    private void releaseWaitingChildGroupIfAdvanced(String parentRunId, String continuationKey) {
        AgentRunView latestParentRunView = this.agentRuntimeService.getRunView(parentRunId);
        if (latestParentRunView.status() != AgentRunStatus.WAITING_CHILD) {
            this.activeWaitingChildGroupsByParent.remove(parentRunId, continuationKey);
            return;
        }
        String latestContinuationKey = buildContinuationKey(parentRunId,
                normalizeWaitingChildRunIds(latestParentRunView.waitingChildRunIds()));
        if (!continuationKey.equals(latestContinuationKey)) {
            this.activeWaitingChildGroupsByParent.remove(parentRunId, continuationKey);
        }
    }

    private void publishMessageCompleted(AgentState state, AgentResponse response) {
        if (state == null || response == null) {
            return;
        }
        AgentStreamEventPublisherSupport.publish(this.agentStreamPublisher, state, AgentIds.newId(), null, 1L,
                AgentStreamEventType.MESSAGE_COMPLETED, AgentStreamPayloadType.MESSAGE, response);
    }

}
