package com.example.m1dwa.controller;

import com.example.m1dwa.dto.ChatMessageRequest;
import com.example.m1dwa.service.ChatService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;

@Controller
@RequiredArgsConstructor
@Slf4j
public class ChatWSController {

    public static final String CHAT_TOPIC = "/topic/chat";
    public static final String CHAT_ERROR_QUEUE = "/queue/chat-errors";

    private final ChatService chatService;
    private final SimpMessagingTemplate messagingTemplate;

    @MessageMapping("/chat")
    public void handleChatMessage(ChatMessageRequest request, Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            log.warn("Message chat rejeté : utilisateur non authentifié");
            return;
        }

        String username = authentication.getName();
        ChatService.ChatProcessResult result = chatService.processMessage(username, request);

        if (result.isSuccess()) {
            messagingTemplate.convertAndSend(CHAT_TOPIC, result.message());
        } else {
            messagingTemplate.convertAndSendToUser(username, CHAT_ERROR_QUEUE, result.error());
        }
    }
}
