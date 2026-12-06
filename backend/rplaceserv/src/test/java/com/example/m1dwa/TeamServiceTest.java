package com.example.m1dwa;

import com.example.m1dwa.config.ConflictException;
import com.example.m1dwa.dto.TeamDetailDTO;
import com.example.m1dwa.dto.TeamInvitationDTO;
import com.example.m1dwa.dto.TeamSummaryDTO;
import com.example.m1dwa.model.Team;
import com.example.m1dwa.model.TeamInvitation;
import com.example.m1dwa.model.TeamInvitationStatus;
import com.example.m1dwa.model.User;
import com.example.m1dwa.model.Wallet;
import com.example.m1dwa.repository.TeamInvitationRepository;
import com.example.m1dwa.repository.TeamRepository;
import com.example.m1dwa.repository.UserRepository;
import com.example.m1dwa.repository.WalletRepository;
import com.example.m1dwa.service.TeamService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TeamServiceTest {

    @Mock private TeamRepository teamRepository;
    @Mock private TeamInvitationRepository teamInvitationRepository;
    @Mock private UserRepository userRepository;
    @Mock private WalletRepository walletRepository;

    @InjectMocks
    private TeamService teamService;

    private User alice;
    private User bob;
    private User charlie;
    private Wallet aliceWallet;

    @BeforeEach
    void setUp() {
        alice = createUser(1L, "alice");
        bob = createUser(2L, "bob");
        charlie = createUser(3L, "charlie");

        aliceWallet = new Wallet();
        aliceWallet.setId(10L);
        aliceWallet.setUser(alice);
        aliceWallet.setMoneys(500L);
    }

    private User createUser(Long id, String username) {
        User u = new User();
        u.setId(id);
        u.setUsername(username);
        u.setPassword("hashed");
        u.setAge(22);
        u.setCountry("FR");
        return u;
    }

    private Team createTeamEntity(Long id, String name, User leader) {
        Team team = new Team();
        team.setId(id);
        team.setName(name);
        team.setLeader(leader);
        team.setCreatedAt(LocalDateTime.now().minusDays(1));
        leader.setTeam(team);
        leader.setTeamJoinedAt(team.getCreatedAt());
        return team;
    }

    // ==================== CREATION (CA-B1 à CA-B5) ====================

    @Test
    void createTeamShouldSucceedWithExact500MoneysAndMinLength3() {
        when(userRepository.findByUsernameWithLock("alice")).thenReturn(Optional.of(alice));
        when(teamRepository.existsByNameIgnoreCase("Abc")).thenReturn(false);
        when(walletRepository.findByUserUsernameWithLock("alice")).thenReturn(Optional.of(aliceWallet));
        when(teamRepository.save(any(Team.class))).thenAnswer(inv -> {
            Team t = inv.getArgument(0);
            t.setId(100L);
            return t;
        });
        TeamInvitation oldPending = new TeamInvitation();
        oldPending.setId(9L);
        oldPending.setStatus(TeamInvitationStatus.PENDING);
        when(teamInvitationRepository.findByInvitedUserIdAndStatusOrderByCreatedAtDesc(1L, TeamInvitationStatus.PENDING))
                .thenReturn(List.of(oldPending));

        TeamDetailDTO result = teamService.createTeam("alice", "  Abc  ");

        assertThat(result.id()).isEqualTo(100L);
        assertThat(result.name()).isEqualTo("Abc");
        assertThat(result.leaderUsername()).isEqualTo("alice");
        assertThat(result.maxMembers()).isEqualTo(10);
        assertThat(result.members()).hasSize(1);
        assertThat(result.members().get(0).role()).isEqualTo("LEADER");
        assertThat(aliceWallet.getMoneys()).isZero();
        assertThat(alice.getTeam()).isNotNull();
        assertThat(oldPending.getStatus()).isEqualTo(TeamInvitationStatus.CANCELLED);
        verify(walletRepository).save(aliceWallet);
    }

    @Test
    void createTeamShouldSucceedWithExactMaxLength30() {
        String name30 = "A".repeat(30);
        when(userRepository.findByUsernameWithLock("alice")).thenReturn(Optional.of(alice));
        when(teamRepository.existsByNameIgnoreCase(name30)).thenReturn(false);
        when(walletRepository.findByUserUsernameWithLock("alice")).thenReturn(Optional.of(aliceWallet));
        when(teamRepository.save(any(Team.class))).thenAnswer(inv -> {
            Team t = inv.getArgument(0);
            t.setId(101L);
            return t;
        });
        when(teamInvitationRepository.findByInvitedUserIdAndStatusOrderByCreatedAtDesc(1L, TeamInvitationStatus.PENDING))
                .thenReturn(List.of());

        TeamDetailDTO result = teamService.createTeam("alice", name30);

        assertThat(result.name()).hasSize(30);
        assertThat(aliceWallet.getMoneys()).isZero();
    }

    @Test
    void createTeamShouldRejectInvalidNameBoundariesAndControlChars() {
        assertThatThrownBy(() -> teamService.createTeam("alice", null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> teamService.createTeam("alice", "   "))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> teamService.createTeam("alice", "  ab  "))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> teamService.createTeam("alice", "A".repeat(31)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> teamService.createTeam("alice", "Alpha\nTeam"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> teamService.createTeam("alice", "Alpha\rTeam"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> teamService.createTeam("alice", "Alpha\tTeam"))
                .isInstanceOf(IllegalArgumentException.class);

        verify(walletRepository, never()).save(any());
        verify(teamRepository, never()).save(any());
    }

    @Test
    void createTeamShouldRejectDuplicateNameCaseInsensitive() {
        when(userRepository.findByUsernameWithLock("alice")).thenReturn(Optional.of(alice));
        when(teamRepository.existsByNameIgnoreCase("alpha")).thenReturn(true);

        assertThatThrownBy(() -> teamService.createTeam("alice", "  alpha "))
                .isInstanceOf(ConflictException.class);

        verify(walletRepository, never()).save(any());
        verify(teamRepository, never()).save(any());
    }

    @Test
    void createTeamShouldRejectWhenUserAlreadyInTeam() {
        createTeamEntity(10L, "Existing", alice);
        when(userRepository.findByUsernameWithLock("alice")).thenReturn(Optional.of(alice));

        assertThatThrownBy(() -> teamService.createTeam("alice", "NewTeam"))
                .isInstanceOf(IllegalStateException.class);

        verify(walletRepository, never()).save(any());
    }

    @Test
    void createTeamShouldRejectWith499MoneysOrMissingWallet() {
        aliceWallet.setMoneys(499L);
        when(userRepository.findByUsernameWithLock("alice")).thenReturn(Optional.of(alice));
        when(teamRepository.existsByNameIgnoreCase("Pixels")).thenReturn(false);
        when(walletRepository.findByUserUsernameWithLock("alice")).thenReturn(Optional.of(aliceWallet));

        assertThatThrownBy(() -> teamService.createTeam("alice", "Pixels"))
                .isInstanceOf(IllegalStateException.class);
        assertThat(aliceWallet.getMoneys()).isEqualTo(499L);

        when(walletRepository.findByUserUsernameWithLock("alice")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> teamService.createTeam("alice", "Pixels"))
                .isInstanceOf(IllegalStateException.class);

        verify(teamRepository, never()).save(any());
    }

    // ==================== INVITATIONS (CA-C1 à CA-C5) ====================

    @Test
    void invitePlayerShouldSucceedWhenTeamHas9Members() {
        Team team = createTeamEntity(10L, "Alpha", alice);
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(alice));
        when(teamRepository.findByIdWithLock(10L)).thenReturn(Optional.of(team));
        when(userRepository.findByUsername("bob")).thenReturn(Optional.of(bob));
        when(userRepository.countByTeamId(10L)).thenReturn(9L);
        when(teamInvitationRepository.existsByTeamIdAndInvitedUserIdAndStatus(10L, 2L, TeamInvitationStatus.PENDING))
                .thenReturn(false);
        when(teamInvitationRepository.save(any(TeamInvitation.class))).thenAnswer(inv -> {
            TeamInvitation i = inv.getArgument(0);
            i.setId(50L);
            return i;
        });

        TeamInvitationDTO dto = teamService.invitePlayer("alice", 10L, "bob");

        assertThat(dto.id()).isEqualTo(50L);
        assertThat(dto.teamName()).isEqualTo("Alpha");
        assertThat(dto.invitedUsername()).isEqualTo("bob");
        assertThat(dto.status()).isEqualTo("PENDING");
    }

    @Test
    void invitePlayerShouldRejectNonLeaderSelfTargetInTeamFullTeamAndDuplicate() {
        Team team = createTeamEntity(10L, "Alpha", alice);
        bob.setTeam(team);

        // Non-leader -> 403
        when(userRepository.findByUsername("bob")).thenReturn(Optional.of(bob));
        when(teamRepository.findByIdWithLock(10L)).thenReturn(Optional.of(team));
        assertThatThrownBy(() -> teamService.invitePlayer("bob", 10L, "charlie"))
                .isInstanceOf(AccessDeniedException.class);

        // Unknown target -> 404
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(alice));
        when(userRepository.findByUsername("ghost")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> teamService.invitePlayer("alice", 10L, "ghost"))
                .isInstanceOf(NoSuchElementException.class);

        // Self-invite -> 400
        assertThatThrownBy(() -> teamService.invitePlayer("alice", 10L, "alice"))
                .isInstanceOf(IllegalArgumentException.class);

        // Target already in team -> 400
        assertThatThrownBy(() -> teamService.invitePlayer("alice", 10L, "bob"))
                .isInstanceOf(IllegalStateException.class);

        // Team full (10 members exact boundary) -> 400
        when(userRepository.findByUsername("charlie")).thenReturn(Optional.of(charlie));
        when(userRepository.countByTeamId(10L)).thenReturn(10L);
        assertThatThrownBy(() -> teamService.invitePlayer("alice", 10L, "charlie"))
                .isInstanceOf(IllegalStateException.class);

        // Duplicate pending invitation -> 409
        when(userRepository.countByTeamId(10L)).thenReturn(5L);
        when(teamInvitationRepository.existsByTeamIdAndInvitedUserIdAndStatus(10L, 3L, TeamInvitationStatus.PENDING))
                .thenReturn(true);
        assertThatThrownBy(() -> teamService.invitePlayer("alice", 10L, "charlie"))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void acceptInvitationShouldJoinTeamAs10thMemberAndCancelOtherPendingInvitations() {
        Team team = createTeamEntity(10L, "Alpha", alice);
        TeamInvitation invitation = new TeamInvitation(50L, team, bob, alice, TeamInvitationStatus.PENDING, LocalDateTime.now());
        TeamInvitation otherInvitation = new TeamInvitation(51L, team, bob, alice, TeamInvitationStatus.PENDING, LocalDateTime.now());

        when(userRepository.findByUsernameWithLock("bob")).thenReturn(Optional.of(bob));
        when(teamInvitationRepository.findById(50L)).thenReturn(Optional.of(invitation));
        when(teamRepository.findByIdWithLock(10L)).thenReturn(Optional.of(team));
        when(userRepository.countByTeamId(10L)).thenReturn(9L);
        when(teamInvitationRepository.findByInvitedUserIdAndStatusOrderByCreatedAtDesc(2L, TeamInvitationStatus.PENDING))
                .thenReturn(List.of(otherInvitation));
        when(userRepository.findByTeamIdOrderByTeamJoinedAtAscIdAsc(10L)).thenReturn(List.of(alice, bob));

        TeamDetailDTO detail = teamService.acceptInvitation("bob", 50L);

        assertThat(bob.getTeam()).isEqualTo(team);
        assertThat(invitation.getStatus()).isEqualTo(TeamInvitationStatus.ACCEPTED);
        assertThat(otherInvitation.getStatus()).isEqualTo(TeamInvitationStatus.CANCELLED);
        assertThat(detail.members()).hasSize(2);
    }

    @Test
    void acceptInvitationShouldRejectWrongRecipientNotPendingAlreadyInTeamOrFullTeam() {
        Team team = createTeamEntity(10L, "Alpha", alice);
        TeamInvitation invitation = new TeamInvitation(50L, team, bob, alice, TeamInvitationStatus.PENDING, LocalDateTime.now());

        // Wrong recipient -> 403
        when(userRepository.findByUsernameWithLock("charlie")).thenReturn(Optional.of(charlie));
        when(teamInvitationRepository.findById(50L)).thenReturn(Optional.of(invitation));
        assertThatThrownBy(() -> teamService.acceptInvitation("charlie", 50L))
                .isInstanceOf(AccessDeniedException.class);

        // Team full at acceptance time (10 members) -> 400
        when(userRepository.findByUsernameWithLock("bob")).thenReturn(Optional.of(bob));
        when(teamRepository.findByIdWithLock(10L)).thenReturn(Optional.of(team));
        when(userRepository.countByTeamId(10L)).thenReturn(10L);
        assertThatThrownBy(() -> teamService.acceptInvitation("bob", 50L))
                .isInstanceOf(IllegalStateException.class);

        // User already joined another team -> 400
        bob.setTeam(team);
        assertThatThrownBy(() -> teamService.acceptInvitation("bob", 50L))
                .isInstanceOf(IllegalStateException.class);

        // Invitation no longer pending -> 400
        bob.setTeam(null);
        invitation.setStatus(TeamInvitationStatus.DECLINED);
        assertThatThrownBy(() -> teamService.acceptInvitation("bob", 50L))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void declineAndCancelInvitationShouldUpdateStatusAndEnforceAuthorization() {
        Team team = createTeamEntity(10L, "Alpha", alice);
        TeamInvitation invitation = new TeamInvitation(50L, team, bob, alice, TeamInvitationStatus.PENDING, LocalDateTime.now());

        when(userRepository.findByUsername("charlie")).thenReturn(Optional.of(charlie));
        when(teamInvitationRepository.findById(50L)).thenReturn(Optional.of(invitation));
        assertThatThrownBy(() -> teamService.declineInvitation("charlie", 50L))
                .isInstanceOf(AccessDeniedException.class);

        when(userRepository.findByUsername("bob")).thenReturn(Optional.of(bob));
        teamService.declineInvitation("bob", 50L);
        assertThat(invitation.getStatus()).isEqualTo(TeamInvitationStatus.DECLINED);

        // Cancel by leader
        TeamInvitation pending2 = new TeamInvitation(52L, team, charlie, alice, TeamInvitationStatus.PENDING, LocalDateTime.now());
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(alice));
        when(teamRepository.findById(10L)).thenReturn(Optional.of(team));
        when(teamInvitationRepository.findById(52L)).thenReturn(Optional.of(pending2));
        teamService.cancelInvitation("alice", 10L, 52L);
        assertThat(pending2.getStatus()).isEqualTo(TeamInvitationStatus.CANCELLED);
    }

    // ==================== LEAVE TEAM (CA-D1 à CA-D4) ====================

    @Test
    void leaveTeamShouldDetachRegularMemberAndKeepTeamAlive() {
        Team team = createTeamEntity(10L, "Alpha", alice);
        bob.setTeam(team);
        bob.setTeamJoinedAt(LocalDateTime.now());

        when(userRepository.findByUsernameWithLock("bob")).thenReturn(Optional.of(bob));
        when(teamRepository.findByIdWithLock(10L)).thenReturn(Optional.of(team));
        when(userRepository.findByTeamIdOrderByTeamJoinedAtAscIdAsc(10L)).thenReturn(List.of(alice, bob));

        teamService.leaveTeam("bob");

        assertThat(bob.getTeam()).isNull();
        assertThat(bob.getTeamJoinedAt()).isNull();
        assertThat(team.getLeader()).isEqualTo(alice);
        verify(teamRepository, never()).delete(any());
    }

    @Test
    void leaveTeamByLeaderShouldPromoteOldestRemainingMember() {
        Team team = createTeamEntity(10L, "Alpha", alice);
        bob.setTeam(team);
        bob.setTeamJoinedAt(LocalDateTime.now().minusHours(5));
        charlie.setTeam(team);
        charlie.setTeamJoinedAt(LocalDateTime.now().minusHours(1));

        when(userRepository.findByUsernameWithLock("alice")).thenReturn(Optional.of(alice));
        when(teamRepository.findByIdWithLock(10L)).thenReturn(Optional.of(team));
        when(userRepository.findByTeamIdOrderByTeamJoinedAtAscIdAsc(10L)).thenReturn(List.of(alice, bob, charlie));

        teamService.leaveTeam("alice");

        assertThat(alice.getTeam()).isNull();
        assertThat(team.getLeader()).isEqualTo(bob);
        verify(teamRepository).save(team);
        verify(teamRepository, never()).delete(any());
    }

    @Test
    void leaveTeamByLastMemberShouldAutoDeleteTeamAndInvitations() {
        Team team = createTeamEntity(10L, "Alpha", alice);

        when(userRepository.findByUsernameWithLock("alice")).thenReturn(Optional.of(alice));
        when(teamRepository.findByIdWithLock(10L)).thenReturn(Optional.of(team));
        when(userRepository.findByTeamIdOrderByTeamJoinedAtAscIdAsc(10L)).thenReturn(List.of(alice));

        teamService.leaveTeam("alice");

        assertThat(alice.getTeam()).isNull();
        verify(teamInvitationRepository).deleteByTeamId(10L);
        verify(teamRepository).delete(team);
    }

    @Test
    void leaveTeamWithoutTeamShouldThrowIllegalState() {
        when(userRepository.findByUsernameWithLock("alice")).thenReturn(Optional.of(alice));

        assertThatThrownBy(() -> teamService.leaveTeam("alice"))
                .isInstanceOf(IllegalStateException.class);
    }

    // ==================== LEADER ACTIONS (CA-E1 à CA-E4) ====================

    @Test
    void renameTeamShouldAllowLeaderAndSameTeamCaseChangeAndRejectDuplicatesOrNonLeader() {
        Team team = createTeamEntity(10L, "alpha", alice);
        Team other = createTeamEntity(20L, "Beta", charlie);
        bob.setTeam(team);

        // Non-leader -> 403
        when(userRepository.findByUsername("bob")).thenReturn(Optional.of(bob));
        when(teamRepository.findById(10L)).thenReturn(Optional.of(team));
        assertThatThrownBy(() -> teamService.renameTeam("bob", 10L, "Gamma"))
                .isInstanceOf(AccessDeniedException.class);

        // Duplicate with another team -> 409
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(alice));
        when(teamRepository.findByNameIgnoreCase("beta")).thenReturn(Optional.of(other));
        assertThatThrownBy(() -> teamService.renameTeam("alice", 10L, "beta"))
                .isInstanceOf(ConflictException.class);

        // Invalid length -> 400
        assertThatThrownBy(() -> teamService.renameTeam("alice", 10L, "ab"))
                .isInstanceOf(IllegalArgumentException.class);

        // Same team case change -> 200
        when(teamRepository.findByNameIgnoreCase("Alpha")).thenReturn(Optional.of(team));
        when(teamRepository.save(team)).thenReturn(team);
        when(userRepository.findByTeamIdOrderByTeamJoinedAtAscIdAsc(10L)).thenReturn(List.of(alice, bob));

        TeamDetailDTO renamed = teamService.renameTeam("alice", 10L, "  Alpha  ");
        assertThat(renamed.name()).isEqualTo("Alpha");
    }

    @Test
    void kickMemberShouldDetachMemberAndRejectSelfKickNonMemberOrNonLeader() {
        Team team = createTeamEntity(10L, "Alpha", alice);
        bob.setTeam(team);

        when(userRepository.findByUsername("bob")).thenReturn(Optional.of(bob));
        when(teamRepository.findById(10L)).thenReturn(Optional.of(team));
        assertThatThrownBy(() -> teamService.kickMember("bob", 10L, "alice"))
                .isInstanceOf(AccessDeniedException.class);

        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(alice));
        assertThatThrownBy(() -> teamService.kickMember("alice", 10L, "alice"))
                .isInstanceOf(IllegalArgumentException.class);

        when(userRepository.findByUsername("charlie")).thenReturn(Optional.of(charlie));
        assertThatThrownBy(() -> teamService.kickMember("alice", 10L, "charlie"))
                .isInstanceOf(IllegalArgumentException.class);

        teamService.kickMember("alice", 10L, "  bob  ");
        assertThat(bob.getTeam()).isNull();
        verify(userRepository).save(bob);
    }

    @Test
    void transferLeadershipShouldSwitchLeaderAndRejectInvalidTargets() {
        Team team = createTeamEntity(10L, "Alpha", alice);
        bob.setTeam(team);

        when(userRepository.findByUsername("bob")).thenReturn(Optional.of(bob));
        when(teamRepository.findById(10L)).thenReturn(Optional.of(team));
        assertThatThrownBy(() -> teamService.transferLeadership("bob", 10L, "alice"))
                .isInstanceOf(AccessDeniedException.class);

        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(alice));
        assertThatThrownBy(() -> teamService.transferLeadership("alice", 10L, "alice"))
                .isInstanceOf(IllegalArgumentException.class);

        when(userRepository.findByUsername("charlie")).thenReturn(Optional.of(charlie));
        assertThatThrownBy(() -> teamService.transferLeadership("alice", 10L, "charlie"))
                .isInstanceOf(IllegalArgumentException.class);

        when(teamRepository.save(team)).thenReturn(team);
        when(userRepository.findByTeamIdOrderByTeamJoinedAtAscIdAsc(10L)).thenReturn(List.of(alice, bob));

        TeamDetailDTO result = teamService.transferLeadership("alice", 10L, "bob");
        assertThat(result.leaderUsername()).isEqualTo("bob");
        assertThat(team.getLeader()).isEqualTo(bob);
    }

    @Test
    void disbandTeamShouldDetachAllMembersAndDeleteInvitationsAndTeam() {
        Team team = createTeamEntity(10L, "Alpha", alice);
        bob.setTeam(team);

        when(userRepository.findByUsernameWithLock("bob")).thenReturn(Optional.of(bob));
        when(teamRepository.findByIdWithLock(10L)).thenReturn(Optional.of(team));
        assertThatThrownBy(() -> teamService.disbandTeam("bob", 10L))
                .isInstanceOf(AccessDeniedException.class);

        when(userRepository.findByUsernameWithLock("alice")).thenReturn(Optional.of(alice));
        when(userRepository.findByTeamIdOrderByTeamJoinedAtAscIdAsc(10L)).thenReturn(List.of(alice, bob));

        teamService.disbandTeam("alice", 10L);

        assertThat(alice.getTeam()).isNull();
        assertThat(bob.getTeam()).isNull();
        verify(teamInvitationRepository).deleteByTeamId(10L);
        verify(userRepository).saveAll(List.of(alice, bob));
        verify(teamRepository).delete(team);
    }

    // ==================== CONSULTATION (CA-F2) ====================

    @Test
    void listTeamsAndGetMyTeamShouldReturnExpectedDTOs() {
        Team team = createTeamEntity(10L, "Alpha", alice);
        when(teamRepository.findAllTeamSummaries(10)).thenReturn(List.of(
                new TeamSummaryDTO(10L, "Alpha", "alice", 4L, 10)
        ));

        List<TeamSummaryDTO> summaries = teamService.listTeams();
        assertThat(summaries).hasSize(1);
        assertThat(summaries.get(0).memberCount()).isEqualTo(4L);
        assertThat(summaries.get(0).maxMembers()).isEqualTo(10);

        when(userRepository.findByUsername("bob")).thenReturn(Optional.of(bob));
        assertThat(teamService.getMyTeam("bob")).isEmpty();

        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(alice));
        when(userRepository.findByTeamIdOrderByTeamJoinedAtAscIdAsc(10L)).thenReturn(List.of(alice));
        assertThat(teamService.getMyTeam("alice")).isPresent();
    }
}
