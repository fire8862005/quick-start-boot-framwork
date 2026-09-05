package org.dw.netty.core.message;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.concurrent.CompletableFuture;

import org.dw.netty.api.message.SendResult;
import org.dw.netty.api.message.SendRoute;
import org.dw.netty.api.message.SendStatus;
import org.dw.netty.api.message.SendTargetType;
import org.dw.netty.api.message.StringMessage;
import org.dw.netty.core.management.ConnectionAliasRegistry;
import org.dw.netty.core.management.ConnectionMessagingService;
import org.junit.jupiter.api.Test;

class DefaultNettyMessageServiceTest {

    @Test
    void shouldReturnTargetNotFoundWhenAliasCannotBeResolved() {
        ConnectionMessagingService messagingService = mock(ConnectionMessagingService.class);
        ConnectionAliasRegistry aliasRegistry = mock(ConnectionAliasRegistry.class);
        DefaultNettyMessageService service = new DefaultNettyMessageService(messagingService, aliasRegistry);

        SendResult result = service.sendByAlias("username", "dw", new StringMessage("hello"))
            .toCompletableFuture()
            .join();

        assertThat(result.target()).isEqualTo("dw");
        assertThat(result.targetType()).isEqualTo(SendTargetType.ALIAS);
        assertThat(result.status()).isEqualTo(SendStatus.TARGET_NOT_FOUND);
    }

    @Test
    void shouldResolveAliasAndPreserveUnderlyingDeliveryResult() {
        ConnectionMessagingService messagingService = mock(ConnectionMessagingService.class);
        ConnectionAliasRegistry aliasRegistry = mock(ConnectionAliasRegistry.class);
        StringMessage message = new StringMessage("hello");
        when(aliasRegistry.resolveConnectionId("username", "dw")).thenReturn("conn-1");
        when(messagingService.send("conn-1", message)).thenReturn(CompletableFuture.completedFuture(SendResult
            .failed("conn-1", SendTargetType.CONNECTION, SendRoute.REMOTE, SendStatus.FAILED, "remote unavailable")));
        DefaultNettyMessageService service = new DefaultNettyMessageService(messagingService, aliasRegistry);

        SendResult result = service.sendByAlias("username", "dw", message).toCompletableFuture().join();

        assertThat(result).isEqualTo(SendResult.failed("dw", SendTargetType.ALIAS, SendRoute.REMOTE, SendStatus.FAILED,
                "remote unavailable"));
        verify(messagingService).send("conn-1", message);
    }

}
