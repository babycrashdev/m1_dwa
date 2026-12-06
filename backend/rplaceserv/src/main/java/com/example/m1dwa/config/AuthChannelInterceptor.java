/*Source: https://towardsdev.com/securing-websocket-connections-with-jwt-in-spring-boot-db6a9a03f882

Debug en partie par IA*/
package com.example.m1dwa.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.stereotype.Component;

import java.security.Principal;

@Component
@RequiredArgsConstructor
@Slf4j
public class AuthChannelInterceptor implements ChannelInterceptor {

    private final JwtUtils jwtUtils;
    private final UserDetailsService userDetailsService;

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null) {
            return message;
        }

        StompCommand command = accessor.getCommand();
        if (StompCommand.CONNECT.equals(command)) {
            String authHeader = accessor.getFirstNativeHeader("Authorization");

            if (authHeader == null || !authHeader.startsWith("Bearer ")) {
                log.warn("Connexion WebSocket rejetée : en-tête Authorization manquant ou invalide");
                throw new MessageDeliveryException(message, "Authentification WebSocket requise");
            }

            String token = authHeader.substring(7);
            if (!jwtUtils.validateJwtToken(token)) {
                log.warn("Connexion WebSocket rejetée : token JWT invalide");
                throw new MessageDeliveryException(message, "Token JWT invalide");
            }

            String username = jwtUtils.getUsernameFromJwtToken(token);
            UserDetails userDetails = userDetailsService.loadUserByUsername(username);
            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities());

            accessor.setUser(authentication);
            log.debug("WebSocket user connecté: {}", username);
        } else if (StompCommand.SUBSCRIBE.equals(command)) {
            Principal user = accessor.getUser();
            String destination = accessor.getDestination();
            if (user == null) {
                log.warn("Souscription WebSocket refusée vers {} : utilisateur non authentifié", destination);
                throw new AccessDeniedException("Authentification requise pour s'abonner");
            }
            if (destination != null && (destination.startsWith("/topic/stats/") || destination.startsWith("/topic/errors/"))) {
                String prefix = destination.startsWith("/topic/stats/") ? "/topic/stats/" : "/topic/errors/";
                String targetUsername = destination.substring(prefix.length());
                if (!targetUsername.equals(user.getName())) {
                    log.warn("Souscription WebSocket refusée vers {} pour l'utilisateur {}",
                            destination, user.getName());
                    throw new AccessDeniedException("Accès refusé au canal privé d'un autre utilisateur");
                }
            } else if (destination != null && destination.startsWith("/queue/")) {
                log.warn("Souscription directe à une file privée refusée vers {} pour l'utilisateur {}",
                        destination, user.getName());
                throw new AccessDeniedException("Accès direct aux files privées interdit");
            } else if (destination != null && destination.startsWith("/user/") && !destination.startsWith("/user/queue/")) {
                log.warn("Souscription WebSocket refusée vers {} pour l'utilisateur {}",
                        destination, user.getName());
                throw new AccessDeniedException("Accès refusé à la file privée d'un autre utilisateur");
            }
        } else if (StompCommand.SEND.equals(command)) {
            Principal user = accessor.getUser();
            String destination = accessor.getDestination();
            if (user == null) {
                log.warn("Envoi WebSocket refusé vers {} : utilisateur non authentifié", destination);
                throw new AccessDeniedException("Authentification requise pour envoyer un message");
            }
            if (destination == null || !destination.startsWith("/app/")) {
                log.warn("Envoi WebSocket refusé vers {} pour l'utilisateur {} : destination non autorisée",
                        destination, user.getName());
                throw new AccessDeniedException("Destination d'envoi WebSocket interdite");
            }
        }

        return message;
    }
}
