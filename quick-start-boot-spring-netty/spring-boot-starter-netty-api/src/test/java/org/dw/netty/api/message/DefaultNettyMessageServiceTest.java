package org.dw.netty.api.message;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.dw.netty.common.message.StringMessage;
import org.dw.netty.core.management.ConnectionAliasRegistry;
import org.dw.netty.core.management.ConnectionMessagingService;
import org.dw.netty.core.management.ConnectionRegistrationService;
import org.junit.jupiter.api.Test;

class DefaultNettyMessageServiceTest {

    @Test
    void shouldSendDirectlyWhenTargetIsRealConnectionId() {
        ConnectionRegistrationService registrationService = mock(ConnectionRegistrationService.class);
        ConnectionMessagingService connectionMessagingService = mock(ConnectionMessagingService.class);
        ConnectionAliasRegistry aliasRegistry = mock(ConnectionAliasRegistry.class);
        DefaultNettyMessageService service = new DefaultNettyMessageService(
                registrationService,
                connectionMessagingService,
                aliasRegistry);

        StringMessage message = new StringMessage("hello");
        service.sendMessage("conn-1", message);

        verify(connectionMessagingService).sendMessage("conn-1", message);
        verify(aliasRegistry, never()).resolveConnectionId("sample-user", "dw");
    }

    @Test
    void shouldResolveAliasOnlyWhenNamespaceIsExplicitlyProvided() {
        ConnectionRegistrationService registrationService = mock(ConnectionRegistrationService.class);
        ConnectionMessagingService connectionMessagingService = mock(ConnectionMessagingService.class);
        ConnectionAliasRegistry aliasRegistry = mock(ConnectionAliasRegistry.class);
        DefaultNettyMessageService service = new DefaultNettyMessageService(
                registrationService,
                connectionMessagingService,
                aliasRegistry);

        StringMessage message = new StringMessage("hello");
        when(aliasRegistry.resolveConnectionId("sample-user", "dw")).thenReturn("conn-2");

        service.sendMessageByAlias("sample-user", "dw", message);

        verify(aliasRegistry).resolveConnectionId("sample-user", "dw");
        verify(connectionMessagingService).sendMessage("conn-2", message);
    }
}
