package org.dw.netty.sample.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.dw.netty.sample.message.ChatMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ChatServiceTest {

    @Mock
    private SampleSessionService sampleSessionService;

    @InjectMocks
    private ChatService chatService;

    @Test
    void shouldDelegatePrivateMessageSendingToSessionService() {
        ChatMessage message = new ChatMessage("dw", "hello", "dw1");
        when(sampleSessionService.sendMessageToUser("dw1", message)).thenReturn(true);

        boolean sent = chatService.sendPrivateMessage(message);

        assertThat(sent).isTrue();
        verify(sampleSessionService).sendMessageToUser("dw1", message);
    }

    @Test
    void shouldNotAutoCreateOnlineStateForOfflineTarget() {
        ChatMessage message = new ChatMessage("dw", "hello", "dw1");
        when(sampleSessionService.sendMessageToUser("dw1", message)).thenReturn(false);

        boolean sent = chatService.sendPrivateMessage(message);

        assertThat(sent).isFalse();
        verify(sampleSessionService).sendMessageToUser("dw1", message);
        verify(sampleSessionService, never()).isUserOnline("dw1");
    }

    @Test
    void shouldBroadcastMessageToOtherOnlineUsersOnly() {
        ChatMessage message = new ChatMessage("dw", "hello");
        when(sampleSessionService.getOnlineUsers()).thenReturn(List.of("dw", "dw1", "dw2"));
        when(sampleSessionService.sendMessageToUser("dw1", message)).thenReturn(true);
        when(sampleSessionService.sendMessageToUser("dw2", message)).thenReturn(true);

        chatService.broadcastMessage(message);

        verify(sampleSessionService, never()).sendMessageToUser("dw", message);
        verify(sampleSessionService).sendMessageToUser("dw1", message);
        verify(sampleSessionService).sendMessageToUser("dw2", message);
    }

}
