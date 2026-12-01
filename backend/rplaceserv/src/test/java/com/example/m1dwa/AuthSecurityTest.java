package com.example.m1dwa;

import com.example.m1dwa.config.GlobalExceptionHandler;
import com.example.m1dwa.config.JwtAuthenticationFilter;
import com.example.m1dwa.config.JwtUtils;
import com.example.m1dwa.controller.AuthController;
import com.example.m1dwa.controller.UserController;
import com.example.m1dwa.dto.UserUpdateDTO;
import com.example.m1dwa.model.User;
import com.example.m1dwa.model.UserStats;
import com.example.m1dwa.model.Wallet;
import com.example.m1dwa.repository.UserRepository;
import com.example.m1dwa.repository.UserStatsRepository;
import com.example.m1dwa.repository.WalletRepository;
import com.example.m1dwa.service.PixelService;
import com.example.m1dwa.service.ScoreboardService;
import com.example.m1dwa.service.SlotService;
import com.example.m1dwa.service.UserStatsService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AuthSecurityTest {

    @Mock private AuthenticationManager authenticationManager;
    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtUtils jwtUtils;
    @Mock private WalletRepository walletRepository;
    @Mock private SlotService slotService;
    @Mock private UserStatsRepository userStatsRepository;
    @Mock private PixelService pixelService;
    @Mock private ScoreboardService scoreboardService;
    @Mock private UserStatsService userStatsService;

    @InjectMocks
    private AuthController authController;

    @InjectMocks
    private UserController userController;

    private MockMvc authMockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        authMockMvc = MockMvcBuilders.standaloneSetup(authController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void registerShouldIgnoreInjectedIdAndPreventMassAssignment() throws Exception {
        when(userRepository.findByUsername("alice")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("secret123")).thenReturn("$2a$encoded");

        String maliciousPayload = """
                {
                  "id": 1,
                  "username": "alice",
                  "password": "secret123",
                  "age": 22,
                  "country": "FR"
                }
                """;

        authMockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(maliciousPayload))
                .andExpect(status().isOk());

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());

        User savedUser = userCaptor.getValue();
        assertThat(savedUser.getId()).isNull();
        assertThat(savedUser.getUsername()).isEqualTo("alice");
        assertThat(savedUser.getPassword()).isEqualTo("$2a$encoded");

        verify(walletRepository).save(any(Wallet.class));
        verify(userStatsRepository).save(any(UserStats.class));
        verify(slotService).initializeSlotsForUser(savedUser);
    }

    @Test
    void userJsonSerializationShouldNotExposePasswordHash() throws Exception {
        User user = new User();
        user.setId(42L);
        user.setUsername("alice");
        user.setPassword("$2a$10$verysecrethash");
        user.setAge(25);
        user.setCountry("FR");

        String json = objectMapper.writeValueAsString(user);

        assertThat(json).contains("alice");
        assertThat(json).doesNotContain("password");
        assertThat(json).doesNotContain("verysecrethash");
    }

    @Test
    void updateProfileShouldRejectPasswordChangeWithoutValidCurrentPassword() {
        User existing = new User();
        existing.setId(10L);
        existing.setUsername("alice");
        existing.setPassword("$2a$oldHash");
        existing.setAge(20);
        existing.setCountry("FR");

        Authentication auth = mock(Authentication.class);
        when(auth.getName()).thenReturn("alice");
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(existing));
        when(passwordEncoder.matches("wrongPass", "$2a$oldHash")).thenReturn(false);

        UserUpdateDTO dtoMissingCurrent = new UserUpdateDTO(null, "newPass123", 21, "FR");
        ResponseEntity<?> resMissing = userController.updateProfile(dtoMissingCurrent, auth);
        assertThat(resMissing.getStatusCode().value()).isEqualTo(400);

        UserUpdateDTO dtoWrongCurrent = new UserUpdateDTO("wrongPass", "newPass123", 21, "FR");
        ResponseEntity<?> resWrong = userController.updateProfile(dtoWrongCurrent, auth);
        assertThat(resWrong.getStatusCode().value()).isEqualTo(400);

        verify(userRepository, never()).save(any());
    }

    @Test
    void updateProfileShouldAcceptPasswordChangeWithValidCurrentPassword() {
        User existing = new User();
        existing.setId(10L);
        existing.setUsername("alice");
        existing.setPassword("$2a$oldHash");
        existing.setAge(20);
        existing.setCountry("FR");

        Authentication auth = mock(Authentication.class);
        when(auth.getName()).thenReturn("alice");
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(existing));
        when(passwordEncoder.matches("oldPass", "$2a$oldHash")).thenReturn(true);
        when(passwordEncoder.encode("newPass123")).thenReturn("$2a$newHash");

        UserUpdateDTO dtoValid = new UserUpdateDTO("oldPass", "newPass123", 21, "BE");
        ResponseEntity<?> res = userController.updateProfile(dtoValid, auth);

        assertThat(res.getStatusCode().value()).isEqualTo(200);
        assertThat(existing.getPassword()).isEqualTo("$2a$newHash");
        assertThat(existing.getAge()).isEqualTo(21);
        assertThat(existing.getCountry()).isEqualTo("BE");
        verify(userRepository).save(existing);
    }

    @Test
    void unauthenticatedOrInvalidJwtShouldReturn401ViaEntryPoint() throws Exception {
        UserDetailsService userDetailsService = mock(UserDetailsService.class);
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter();
        ReflectionTestUtils.setField(filter, "jwtUtils", jwtUtils);
        ReflectionTestUtils.setField(filter, "userDetailsService", userDetailsService);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/user/me");
        request.addHeader("Authorization", "Bearer invalid.jwt.token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain filterChain = mock(FilterChain.class);

        when(jwtUtils.validateJwtToken("invalid.jwt.token")).thenReturn(false);

        try {
            filter.doFilter(request, response, filterChain);
            assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
            verify(filterChain).doFilter(request, response);

            HttpStatusEntryPoint entryPoint = new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED);
            entryPoint.commence(request, response, new InsufficientAuthenticationException("Unauthorized"));
            assertThat(response.getStatus()).isEqualTo(401);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void initializeSlotsForUserShouldNotUseRequiresNewPropagation() throws Exception {
        Transactional tx = SlotService.class
                .getMethod("initializeSlotsForUser", User.class)
                .getAnnotation(Transactional.class);

        assertThat(tx).isNotNull();
        assertThat(tx.propagation()).isEqualTo(Propagation.REQUIRED);
    }
}
