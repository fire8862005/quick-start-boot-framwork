package org.dw.reliablemessage.observability;

import java.util.Map;

import org.springframework.boot.actuate.endpoint.annotation.Endpoint;
import org.springframework.boot.actuate.endpoint.annotation.ReadOperation;
import org.springframework.boot.actuate.endpoint.annotation.Selector;
import org.springframework.boot.actuate.endpoint.annotation.WriteOperation;
import org.springframework.lang.Nullable;

/**
 * reliable-message 1 期运维入口。
 */
@Endpoint(id = "reliableMessageOps")
public class ReliableMessageOpsEndpoint {

    private final ReliableMessageOpsService opsService;

    public ReliableMessageOpsEndpoint(ReliableMessageOpsService opsService) {
        this.opsService = opsService;
    }

    @ReadOperation
    public Map<String, Object> current() {
        return opsService.currentState();
    }

    @ReadOperation
    public Map<String, Object> parked(@Selector String resource,
                                      String digest,
                                      String listenerId,
                                      String groupId,
                                      String status,
                                      Integer limit) {
        if (!"parked".equals(resource)) {
            return Map.of("status", "not_found", "message", "unsupported-read-resource");
        }
        return opsService.queryParked(digest, listenerId, groupId, status, limit);
    }

    @WriteOperation
    public Map<String, Object> operate(@Selector String action,
                                       @Nullable String listenerId,
                                       @Nullable String parkedId) {
        return switch (action) {
            case "pauseListener" -> opsService.pauseListener(listenerId);
            case "resumeListener" -> opsService.resumeListener(listenerId);
            case "triggerCompensationNow" -> opsService.triggerCompensationNow();
            case "replayParked" -> opsService.replayParked(parkedId);
            default -> Map.of("status", "not_found", "message", "unsupported-action");
        };
    }
}
