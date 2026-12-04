package com.example.m1dwa;

import com.example.m1dwa.config.ConflictException;
import com.example.m1dwa.config.GlobalExceptionHandler;
import com.example.m1dwa.config.JwtAuthenticationFilter;
import com.example.m1dwa.config.JwtUtils;
import com.example.m1dwa.controller.TeamController;
import com.example.m1dwa.controller.UserController;
import com.example.m1dwa.dto.TeamDetailDTO;
import com.example.m1dwa.dto.TeamMemberDTO;
import com.example.m1dwa.dto.UserTeamInfoDTO;
import com.example.m1dwa.model.Team;
import com.example.m1dwa.model.User;
import com.example.m1dwa.model.Wallet;
import com.example.m1dwa.repository.UserRepository;
import com.example.m1dwa.repository.WalletRepository;
import com.example.m1dwa.service.PixelService;
import com.example.m1dwa.service.ScoreboardService;
import com.example.m1dwa.service.TeamService;
import com.example.m1dwa.service.UserStatsService;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class TeamControllerAndSecurityTest {

    @Mock private TeamService teamService;
    @Mock private JwtUtils jwtUtils;
    @Mock private UserRepository userRepository;
    @Mock private WalletRepository walletRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private PixelService pixelService;
    @Mock private ScoreboardService scoreboardService;
    @Mock private UserStatsService userStatsService;

    @InjectMocks
    private TeamController teamController;

    @InjectMocks
    private UserController userController;

    private MockMvc teamMockMvc;
    private Authentication aliceAuth;

    @BeforeEach
    void setUp() {
        teamMockMvc = MockMvcBuilders.standaloneSetup(teamController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        aliceAuth = mock(Authentication.class);
        lenient().when(aliceAuth.getName()).thenReturn("alice");
    }

    @Test
    void unauthenticatedRequestToTeamsShouldReturn401ViaEntryPoint() throws Exception {
        UserDetailsService userDetailsService = mock(UserDetailsService.class);
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter();
        ReflectionTestUtils.setField(filter, "jwtUtils", jwtUtils);
        ReflectionTestUtils.setField(filter, "userDetailsService", userDetailsService);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/teams");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain filterChain = mock(FilterChain.class);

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
    void createTeamEndpointShouldReturn201AndMap400And409() throws Exception {
        TeamDetailDTO dto = new TeamDetailDTO(
                10L, "Alpha", "alice", 10, LocalDateTime.now(),
                List.of(new TeamMemberDTO("alice", "LEADER", LocalDateTime.now()))
        );
        when(teamService.createTeam("alice", "Alpha")).thenReturn(dto);

        teamMockMvc.perform(post("/api/teams")
                        .principal(aliceAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Alpha\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Alpha"))
                .andExpect(jsonPath("$.leaderUsername").value("alice"));

        when(teamService.createTeam("alice", "ab")).thenThrow(new IllegalArgumentException("Nom invalide"));
        teamMockMvc.perform(post("/api/teams")
                        .principal(aliceAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"ab\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        when(teamService.createTeam("alice", "Taken")).thenThrow(new ConflictException("Déjà pris"));
        teamMockMvc.perform(post("/api/teams")
                        .principal(aliceAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Taken\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CONFLICT"));
    }

    @Test
    void endpointsShouldMap403ForNonLeader404ForMissingTeamAnd204ForNoTeam() throws Exception {
        when(teamService.renameTeam("alice", 10L, "NewName")).thenThrow(new AccessDeniedException("Refusé"));
        teamMockMvc.perform(put("/api/teams/10/name")
                        .principal(aliceAuth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"NewName\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("FORBIDDEN"));

        when(teamService.getTeamById(999L)).thenThrow(new NoSuchElementException("Introuvable"));
        teamMockMvc.perform(get("/api/teams/999").principal(aliceAuth))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        when(teamService.getMyTeam("alice")).thenReturn(Optional.empty());
        teamMockMvc.perform(get("/api/teams/me").principal(aliceAuth))
                .andExpect(status().isNoContent());
    }

    @Test
    @SuppressWarnings("unchecked")
    void getCurrentUserShouldIncludeTeamInfoForLeaderMemberAndNullWhenNoTeam() {
        User alice = new User();
        alice.setId(1L);
        alice.setUsername("alice");
        alice.setAge(22);
        alice.setCountry("FR");

        Wallet wallet = new Wallet();
        wallet.setUser(alice);
        wallet.setMoneys(1200L);
        wallet.setPixelRecordSeconds(45L);

        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(alice));
        when(walletRepository.findByUserUsername("alice")).thenReturn(Optional.of(wallet));
        when(scoreboardService.getRecord(alice, 45L)).thenReturn(45L);

        // 1. Without team -> team is null
        ResponseEntity<?> resNoTeam = userController.getCurrentUser(aliceAuth);
        assertThat(resNoTeam.getStatusCode().value()).isEqualTo(200);
        Map<String, Object> bodyNoTeam = (Map<String, Object>) resNoTeam.getBody();
        assertThat(bodyNoTeam).containsKey("team");
        assertThat(bodyNoTeam.get("team")).isNull();

        // 2. As leader -> role = LEADER
        Team team = new Team();
        team.setId(10L);
        team.setName("Alpha");
        team.setLeader(alice);
        alice.setTeam(team);

        ResponseEntity<?> resLeader = userController.getCurrentUser(aliceAuth);
        Map<String, Object> bodyLeader = (Map<String, Object>) resLeader.getBody();
        UserTeamInfoDTO leaderInfo = (UserTeamInfoDTO) bodyLeader.get("team");
        assertThat(leaderInfo).isEqualTo(new UserTeamInfoDTO(10L, "Alpha", "LEADER"));

        // 3. As regular member -> role = MEMBER
        User bob = new User();
        bob.setId(2L);
        bob.setUsername("bob");
        team.setLeader(bob);

        ResponseEntity<?> resMember = userController.getCurrentUser(aliceAuth);
        Map<String, Object> bodyMember = (Map<String, Object>) resMember.getBody();
        UserTeamInfoDTO memberInfo = (UserTeamInfoDTO) bodyMember.get("team");
        assertThat(memberInfo).isEqualTo(new UserTeamInfoDTO(10L, "Alpha", "MEMBER"));
    }
}
