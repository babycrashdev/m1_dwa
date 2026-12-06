package com.example.m1dwa;

import com.example.m1dwa.config.AuthChannelInterceptor;
import com.example.m1dwa.config.JwtUtils;
import com.example.m1dwa.controller.PixelWSController;
import com.example.m1dwa.service.PixelService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WebSocketSecurityTest {

    @Mock private UserDetailsService userDetailsService;
    @Mock private MessageChannel messageChannel;

    private JwtUtils jwtUtils;
    private AuthChannelInterceptor interceptor;

    @BeforeEach
    void setUp() {
        jwtUtils = new JwtUtils();
        ReflectionTestUtils.setField(jwtUtils, "jwtSecret", "0123456789abcdef0123456789abcdef0123456789abcdef");
        ReflectionTestUtils.setField(jwtUtils, "jwtExpirationMs", 3_600_000L);
        ReflectionTestUtils.invokeMethod(jwtUtils, "validateConfiguration");

        interceptor = new AuthChannelInterceptor(jwtUtils, userDetailsService);
    }

    @Test
    void connectShouldRejectMissingAuthorizationHeader() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        assertThatThrownBy(() -> interceptor.preSend(message, messageChannel))
                .isInstanceOf(MessageDeliveryException.class);
    }

    @Test
    void connectShouldRejectInvalidJwtToken() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setNativeHeader("Authorization", "Bearer invalid.jwt.token");
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        assertThatThrownBy(() -> interceptor.preSend(message, messageChannel))
                .isInstanceOf(MessageDeliveryException.class);
    }

    @Test
    void connectShouldAuthenticateValidJwtToken() {
        String token = jwtUtils.generateJwtToken("alice");
        UserDetails userDetails = new User("alice", "hash", List.of(new SimpleGrantedAuthority("ROLE_USER")));
        when(userDetailsService.loadUserByUsername("alice")).thenReturn(userDetails);

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setNativeHeader("Authorization", "Bearer " + token);
        accessor.setLeaveMutable(true);
        Message<byte[]> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        Message<?> result = interceptor.preSend(message, messageChannel);

        assertThat(result).isNotNull();
        assertThat(accessor.getUser()).isNotNull();
        assertThat(accessor.getUser().getName()).isEqualTo("alice");
    }

    @Test
    void subscribeShouldRestrictPrivateStatsTopicToMatchingUser() {
        UsernamePasswordAuthenticationToken aliceAuth = new UsernamePasswordAuthenticationToken(
                "alice", null, List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );

        StompHeaderAccessor forbiddenAccessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        forbiddenAccessor.setDestination("/topic/stats/bob");
        forbiddenAccessor.setUser(aliceAuth);
        Message<byte[]> forbiddenMsg = MessageBuilder.createMessage(new byte[0], forbiddenAccessor.getMessageHeaders());

        assertThatThrownBy(() -> interceptor.preSend(forbiddenMsg, messageChannel))
                .isInstanceOf(AccessDeniedException.class);

        StompHeaderAccessor allowedAccessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        allowedAccessor.setDestination("/topic/stats/alice");
        allowedAccessor.setUser(aliceAuth);
        Message<byte[]> allowedMsg = MessageBuilder.createMessage(new byte[0], allowedAccessor.getMessageHeaders());

        assertThat(interceptor.preSend(allowedMsg, messageChannel)).isNotNull();
    }

    @Test
    void subscribeShouldRestrictPrivateErrorsTopicToMatchingUser() {
        UsernamePasswordAuthenticationToken aliceAuth = new UsernamePasswordAuthenticationToken(
                "alice", null, List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );

        StompHeaderAccessor forbiddenAccessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        forbiddenAccessor.setDestination("/topic/errors/bob");
        forbiddenAccessor.setUser(aliceAuth);
        Message<byte[]> forbiddenMsg = MessageBuilder.createMessage(new byte[0], forbiddenAccessor.getMessageHeaders());

        assertThatThrownBy(() -> interceptor.preSend(forbiddenMsg, messageChannel))
                .isInstanceOf(AccessDeniedException.class);

        StompHeaderAccessor allowedAccessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        allowedAccessor.setDestination("/topic/errors/alice");
        allowedAccessor.setUser(aliceAuth);
        Message<byte[]> allowedMsg = MessageBuilder.createMessage(new byte[0], allowedAccessor.getMessageHeaders());

        assertThat(interceptor.preSend(allowedMsg, messageChannel)).isNotNull();
    }

    @Test
    void wsControllerShouldSendErrorToUserErrorTopicOnIllegalArgumentException() {
        PixelService pixelService = mock(PixelService.class);
        SimpMessagingTemplate messagingTemplate = mock(SimpMessagingTemplate.class);
        PixelWSController controller = new PixelWSController(pixelService, messagingTemplate);

        UsernamePasswordAuthenticationToken aliceAuth = new UsernamePasswordAuthenticationToken(
                "alice", null, List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );

        controller.handlePlacementException(
                new IllegalArgumentException("Trop proche d'une Capitale existante (rayon min. 10 blocs)"),
                aliceAuth
        );

        verify(messagingTemplate).convertAndSend(
                "/topic/errors/alice",
                Map.of("message", "Trop proche d'une Capitale existante (rayon min. 10 blocs)")
        );
    }

    @Test
    void wsControllerShouldMaskTechnicalRuntimeExceptionMessage() {
        PixelService pixelService = mock(PixelService.class);
        SimpMessagingTemplate messagingTemplate = mock(SimpMessagingTemplate.class);
        PixelWSController controller = new PixelWSController(pixelService, messagingTemplate);

        UsernamePasswordAuthenticationToken aliceAuth = new UsernamePasswordAuthenticationToken(
                "alice", null, List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );

        controller.handleTechnicalPlacementException(
                new RuntimeException("SQLConstraintViolation: sensitive internal table detail"),
                aliceAuth
        );

        verify(messagingTemplate).convertAndSend(
                "/topic/errors/alice",
                Map.of("message", "Erreur interne lors du placement")
        );
    }
}
