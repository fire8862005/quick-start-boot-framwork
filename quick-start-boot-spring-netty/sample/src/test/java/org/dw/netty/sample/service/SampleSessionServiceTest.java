package org.dw.netty.sample.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.dw.netty.api.message.NettyMessageService;
import org.dw.netty.sample.message.ResponseMessage;
import org.dw.netty.sample.service.SampleSessionService.UserSession;
import org.dw.netty.sample.support.SampleConnectionAliasNamespaces;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SampleSessionServiceTest {

    @Mock
    private NettyMessageService nettyMessageService;

    @InjectMocks
    private SampleSessionService sampleSessionService;

    @Test
    void shouldRegisterLoginSessionAndRefreshBusinessAliases() {
        UserSession previousSession = sampleSessionService.registerMockSession(
                "dw", "web", "1.0.0", "device-old");
        clearInvocations(nettyMessageService);

        UserSession session = sampleSessionService.registerLoginSession(
                "dw", "conn-1", "web", "1.0.1", "device-new");

        assertThat(session.getUsername()).isEqualTo("dw");
        assertThat(session.getClientVersion()).isEqualTo("1.0.1");
        assertThat(session.getSessionId()).isNotEqualTo(previousSession.getSessionId());
        verify(nettyMessageService).unbindConnectionAlias(
                SampleConnectionAliasNamespaces.SESSION_ID,
                previousSession.getSessionId());
        verify(nettyMessageService).bindConnectionAlias(
                SampleConnectionAliasNamespaces.USERNAME,
                "dw",
                "conn-1");
        verify(nettyMessageService).bindConnectionAlias(
                SampleConnectionAliasNamespaces.SESSION_ID,
                session.getSessionId(),
                "conn-1");
    }

    @Test
    void shouldRegisterMockSessionWithoutBindingAliases() {
        UserSession session = sampleSessionService.registerMockSession(
                "dw", "web", "1.0.0", "test-device");

        assertThat(session.getUsername()).isEqualTo("dw");
        assertThat(session.getClientType()).isEqualTo("web");
        verify(nettyMessageService, never()).bindConnectionAlias(
                SampleConnectionAliasNamespaces.USERNAME,
                "dw",
                "conn-1");
    }

    @Test
    void shouldExposeOnlineUsersFromInternalStore() {
        sampleSessionService.registerMockSession("dw", "web", "1.0.0", "device-1");
        sampleSessionService.registerMockSession("dw1", "web", "1.0.0", "device-2");

        assertThat(sampleSessionService.isUserOnline("dw")).isTrue();
        assertThat(sampleSessionService.getOnlineUserCount()).isEqualTo(2);
        assertThat(sampleSessionService.getOnlineUsers()).containsExactlyInAnyOrder("dw", "dw1");
        assertThat(sampleSessionService.getUserSession("dw")).isNotNull();
    }

    @Test
    void shouldSendMessageByUsernameAliasWhenUserOnline() {
        UserSession session = sampleSessionService.registerMockSession("dw", "web", "1.0.0", "device-1");
        ResponseMessage response = ResponseMessage.success(java.util.Map.of("status", "ok"));
        clearInvocations(nettyMessageService);

        boolean sent = sampleSessionService.sendMessageToUser(session.getUsername(), response);

        assertThat(sent).isTrue();
        verify(nettyMessageService).sendMessageByAlias(
                SampleConnectionAliasNamespaces.USERNAME,
                session.getUsername(),
                response);
    }

    @Test
    void shouldBroadcastGenericMessage() {
        ResponseMessage response = ResponseMessage.success(java.util.Map.of("status", "ok"));

        sampleSessionService.broadcast(response);

        verify(nettyMessageService).broadcastMessage(response);
    }

    @Test
    void shouldLogoutAndClearBusinessAliases() {
        UserSession registeredSession = sampleSessionService.registerLoginSession(
                "dw", "conn-1", "web", "1.0.0", "device-1");
        clearInvocations(nettyMessageService);

        UserSession session = sampleSessionService.logout("dw");

        assertThat(session).isSameAs(registeredSession);
        assertThat(sampleSessionService.isUserOnline("dw")).isFalse();
        verify(nettyMessageService).unbindConnectionAlias(SampleConnectionAliasNamespaces.USERNAME, "dw");
        verify(nettyMessageService).unbindConnectionAlias(SampleConnectionAliasNamespaces.SESSION_ID, registeredSession.getSessionId());
    }

    @Test
    void shouldBindClientIdAsSampleBusinessAlias() {
        when(nettyMessageService.bindConnectionAlias(
                SampleConnectionAliasNamespaces.CLIENT_ID,
                "client-1",
                "conn-1")).thenReturn(true);

        boolean bound = sampleSessionService.bindClientConnection("client-1", "conn-1");

        assertThat(bound).isTrue();
        verify(nettyMessageService).bindConnectionAlias(
                SampleConnectionAliasNamespaces.CLIENT_ID,
                "client-1",
                "conn-1");
    }

    @Test
    void shouldSendMessageByClientAlias() {
        ResponseMessage response = ResponseMessage.success(java.util.Map.of("status", "ok"));

        sampleSessionService.sendMessageToClient("client-1", response);

        verify(nettyMessageService).sendMessageByAlias(
                SampleConnectionAliasNamespaces.CLIENT_ID,
                "client-1",
                response);
    }
}
