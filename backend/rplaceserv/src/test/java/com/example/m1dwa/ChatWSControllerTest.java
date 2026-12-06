package com.example.m1dwa;

import com.example.m1dwa.controller.ChatWSController;
import com.example.m1dwa.dto.ChatErrorDTO;
import com.example.m1dwa.dto.ChatMessageDTO;
import com.example.m1dwa.dto.ChatMessageRequest;
import com.example.m1dwa.service.ChatService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatWSControllerTest {

    @Mock
    private ChatService chatService;

    @Mock
    private SimpMessagingTemplate messagingTemplate;

    private ChatWSController controller;

    @BeforeEach
    void setUp() {
        controller = new ChatWSController(chatService, messagingTemplate);
    }

    @Test
    void handleChatMessageShouldBroadcastToGlobalTopicWhenValid() {
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                "alice", null, List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );
        ChatMessageRequest request = new ChatMessageRequest("Salut !");
        ChatMessageDTO dto = new ChatMessageDTO("alice", "Salut !", Instant.parse("2026-12-04T16:00:00Z"));
        when(chatService.processMessage("alice", request))
                .thenReturn(new ChatService.ChatProcessResult(dto, null));

        controller.handleChatMessage(request, auth);

        verify(messagingTemplate).convertAndSend(ChatWSController.CHAT_TOPIC, dto);
        verifyNoMoreInteractions(messagingTemplate);
    }

    @Test
    void handleChatMessageShouldSendPrivateErrorOnlyToSenderWhenRejected() {
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                "alice", null, List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );
        ChatMessageRequest request = new ChatMessageRequest("a".repeat(201));
        ChatErrorDTO error = new ChatErrorDTO(
                ChatService.ERROR_MESSAGE_TOO_LONG,
                "Le message dépasse la limite de 200 caractères.",
                Instant.parse("2026-12-04T16:00:00Z")
        );
        when(chatService.processMessage("alice", request))
                .thenReturn(new ChatService.ChatProcessResult(null, error));

        controller.handleChatMessage(request, auth);

        verify(messagingTemplate).convertAndSendToUser("alice", ChatWSController.CHAT_ERROR_QUEUE, error);
        verifyNoMoreInteractions(messagingTemplate);
    }

    @Test
    void handleChatMessageShouldIgnoreUnauthenticatedCalls() {
        controller.handleChatMessage(new ChatMessageRequest("Test"), null);

        UsernamePasswordAuthenticationToken unauthenticated = new UsernamePasswordAuthenticationToken("alice", null);
        controller.handleChatMessage(new ChatMessageRequest("Test"), unauthenticated);

        verifyNoInteractions(chatService, messagingTemplate);
    }
}
