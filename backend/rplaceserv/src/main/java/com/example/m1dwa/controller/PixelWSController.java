package com.example.m1dwa.controller;

import com.example.m1dwa.dto.PixelDTO;
import com.example.m1dwa.dto.PlacePixelRequest;
import com.example.m1dwa.service.PixelService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.SendTo;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;

import java.util.Map;

@Controller
@RequiredArgsConstructor
@Slf4j
public class PixelWSController {

    private final PixelService pixelService;
    private final org.springframework.messaging.simp.SimpMessagingTemplate messagingTemplate;

    @MessageMapping("/place")
    @SendTo("/topic/board")
    public PixelDTO handlePlacePixel(PlacePixelRequest request, Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            log.error("Utilisateur non authentifié");
            return null;
        }

        if (request == null) {
            return null;
        }
        String username = authentication.getName();
        return pixelService.placePixel(request, username);
    }

    @MessageMapping("/place-brush")
    public void handlePlaceBrush(java.util.List<PlacePixelRequest> requests, Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            log.error("Utilisateur non authentifié");
            return;
        }
        if (requests == null || requests.isEmpty()) {
            return;
        }

        String username = authentication.getName();
        java.util.List<PixelDTO> results = pixelService.placePixels(requests, username);

        if (!results.isEmpty()) {
            messagingTemplate.convertAndSend("/topic/board", results);
        }
    }

    @MessageExceptionHandler(IllegalArgumentException.class)
    public void handlePlacementException(IllegalArgumentException ex, Authentication authentication) {
        String message = ex.getMessage() != null && !ex.getMessage().isBlank()
                ? ex.getMessage()
                : "Placement refusé";
        sendPlacementError(authentication, message);
    }

    @MessageExceptionHandler(RuntimeException.class)
    public void handleTechnicalPlacementException(RuntimeException ex, Authentication authentication) {
        log.error("Erreur technique WebSocket lors du placement pour {}",
                authentication != null ? authentication.getName() : "anonyme", ex);
        sendPlacementError(authentication, "Erreur interne lors du placement");
    }

    private void sendPlacementError(Authentication authentication, String message) {
        if (authentication != null && authentication.isAuthenticated()) {
            log.debug("Erreur WebSocket envoyée à {} : {}", authentication.getName(), message);
            messagingTemplate.convertAndSend(
                    "/topic/errors/" + authentication.getName(),
                    Map.of("message", message)
            );
        } else {
            log.warn("Erreur WebSocket pour utilisateur non authentifié : {}", message);
        }
    }
}
