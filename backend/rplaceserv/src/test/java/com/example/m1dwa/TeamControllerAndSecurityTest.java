package com.example.m1dwa;

import com.example.m1dwa.config.ConflictException;
import com.example.m1dwa.config.GlobalExceptionHandler;
import com.example.m1dwa.config.JwtAuthenticationFilter;
import com.example.m1dwa.config.JwtUtils;
import com.example.m1dwa.config.SecurityConfig;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = TeamController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, GlobalExceptionHandler.class})
class TeamControllerAndSecurityTest {

    private static final String VALID_TOKEN = "valid.jwt.token";
    private static final String AUTH_HEADER = "Bearer " + VALID_TOKEN;

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private TeamService teamService;

    @MockBean
    private JwtUtils jwtUtils;

    @MockBean
    private UserDetailsService userDetailsService;

    @BeforeEach
    void setUp() {
        UserDetails aliceDetails = new org.springframework.security.core.userdetails.User(
                "alice", "hash", List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );
        when(jwtUtils.validateJwtToken(VALID_TOKEN)).thenReturn(true);
        when(jwtUtils.getUsernameFromJwtToken(VALID_TOKEN)).thenReturn("alice");
        when(userDetailsService.loadUserByUsername("alice")).thenReturn(aliceDetails);
    }

    @Test
    void unauthenticatedAndInvalidJwtRequestsToTeamsMeShouldReturn401ThroughSecurityChain() throws Exception {
        mockMvc.perform(get("/api/teams/me"))
                .andExpect(status().isUnauthorized());

        when(jwtUtils.validateJwtToken("invalid.token")).thenReturn(false);
        mockMvc.perform(get("/api/teams/me")
                        .header("Authorization", "Bearer invalid.token"))
                .andExpect(status().isUnauthorized());

        when(teamService.getMyTeam("alice")).thenReturn(Optional.empty());
        mockMvc.perform(get("/api/teams/me")
                        .header("Authorization", AUTH_HEADER))
                .andExpect(status().isNoContent());
    }

    @Test
    void createTeamEndpointShouldReturn201AndMap400And409() throws Exception {
        TeamDetailDTO dto = new TeamDetailDTO(
                10L, "Alpha", "alice", 10, LocalDateTime.now(),
                List.of(new TeamMemberDTO("alice", "LEADER", LocalDateTime.now()))
        );
        when(teamService.createTeam("alice", "Alpha")).thenReturn(dto);

        mockMvc.perform(post("/api/teams")
                        .header("Authorization", AUTH_HEADER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Alpha\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Alpha"))
                .andExpect(jsonPath("$.leaderUsername").value("alice"));

        when(teamService.createTeam("alice", "ab")).thenThrow(new IllegalArgumentException("Nom invalide"));
        mockMvc.perform(post("/api/teams")
                        .header("Authorization", AUTH_HEADER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"ab\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        when(teamService.createTeam("alice", "Taken")).thenThrow(new ConflictException("Déjà pris"));
        mockMvc.perform(post("/api/teams")
                        .header("Authorization", AUTH_HEADER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Taken\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CONFLICT"));
    }

    @Test
    void endpointsShouldMap403ForNonLeader404ForMissingTeamAnd204ForNoTeam() throws Exception {
        when(teamService.renameTeam("alice", 10L, "NewName")).thenThrow(new AccessDeniedException("Refusé"));
        mockMvc.perform(put("/api/teams/10/name")
                        .header("Authorization", AUTH_HEADER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"NewName\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("FORBIDDEN"));

        when(teamService.getTeamById(999L)).thenThrow(new NoSuchElementException("Introuvable"));
        mockMvc.perform(get("/api/teams/999")
                        .header("Authorization", AUTH_HEADER))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        when(teamService.getMyTeam("alice")).thenReturn(Optional.empty());
        mockMvc.perform(get("/api/teams/me")
                        .header("Authorization", AUTH_HEADER))
                .andExpect(status().isNoContent());
    }

    @Test
    void exceptionHandlerShouldMapDataIntegrityTo409TypeMismatchTo400AndUnexpectedRuntimeTo500() throws Exception {
        when(teamService.createTeam("alice", "RaceTeam"))
                .thenThrow(new DataIntegrityViolationException("Duplicate entry 'RaceTeam' for key 'UK_teams_name'"));
        mockMvc.perform(post("/api/teams")
                        .header("Authorization", AUTH_HEADER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"RaceTeam\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CONFLICT"))
                .andExpect(jsonPath("$.message").value("Conflit avec une ressource existante"));

        mockMvc.perform(get("/api/teams/not-a-number")
                        .header("Authorization", AUTH_HEADER))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        when(teamService.getTeamById(42L)).thenThrow(new RuntimeException("internal db details"));
        mockMvc.perform(get("/api/teams/42")
                        .header("Authorization", AUTH_HEADER))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error").value("INTERNAL_SERVER_ERROR"))
                .andExpect(jsonPath("$.message").value("Erreur interne du serveur"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void getCurrentUserShouldIncludeTeamInfoForLeaderMemberAndNullWhenNoTeam() {
        UserRepository userRepository = mock(UserRepository.class);
        WalletRepository walletRepository = mock(WalletRepository.class);
        ScoreboardService scoreboardService = mock(ScoreboardService.class);

        UserController userController = new UserController();
        ReflectionTestUtils.setField(userController, "userRepository", userRepository);
        ReflectionTestUtils.setField(userController, "walletRepository", walletRepository);
        ReflectionTestUtils.setField(userController, "passwordEncoder", mock(PasswordEncoder.class));
        ReflectionTestUtils.setField(userController, "pixelService", mock(PixelService.class));
        ReflectionTestUtils.setField(userController, "scoreboardService", scoreboardService);
        ReflectionTestUtils.setField(userController, "userStatsService", mock(UserStatsService.class));

        Authentication aliceAuth = mock(Authentication.class);
        when(aliceAuth.getName()).thenReturn("alice");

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
