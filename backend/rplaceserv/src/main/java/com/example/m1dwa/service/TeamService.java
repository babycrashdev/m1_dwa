package com.example.m1dwa.service;

import com.example.m1dwa.config.ConflictException;
import com.example.m1dwa.dto.TeamDetailDTO;
import com.example.m1dwa.dto.TeamInvitationDTO;
import com.example.m1dwa.dto.TeamMemberDTO;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

@Service
public class TeamService {

    public static final long CREATION_COST = 500L;
    public static final int MAX_MEMBERS = 10;
    public static final int MIN_NAME_LENGTH = 3;
    public static final int MAX_NAME_LENGTH = 30;
    public static final String ROLE_LEADER = "LEADER";
    public static final String ROLE_MEMBER = "MEMBER";

    @Autowired
    private TeamRepository teamRepository;

    @Autowired
    private TeamInvitationRepository teamInvitationRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private WalletRepository walletRepository;

    @Transactional
    public TeamDetailDTO createTeam(String username, String rawName) {
        String normalizedName = validateAndNormalizeName(rawName);
        User user = getUserWithLockOrThrow(username);

        if (user.getTeam() != null) {
            throw new IllegalStateException("Vous appartenez déjà à une équipe");
        }

        if (teamRepository.existsByNameIgnoreCase(normalizedName)) {
            throw new ConflictException("Ce nom d'équipe est déjà utilisé");
        }

        Wallet wallet = walletRepository.findByUserUsernameWithLock(username)
                .orElseThrow(() -> new IllegalStateException("Solde insuffisant : 500 moneys requis pour créer une équipe"));

        if (wallet.getMoneys() < CREATION_COST) {
            throw new IllegalStateException("Solde insuffisant : 500 moneys requis pour créer une équipe");
        }

        wallet.setMoneys(wallet.getMoneys() - CREATION_COST);
        walletRepository.save(wallet);

        LocalDateTime now = LocalDateTime.now();
        Team team = new Team();
        team.setName(normalizedName);
        team.setLeader(user);
        team.setCreatedAt(now);
        Team savedTeam = teamRepository.save(team);

        user.setTeam(savedTeam);
        user.setTeamJoinedAt(now);
        userRepository.save(user);

        cancelOtherPendingInvitations(user.getId(), null);

        return toDetailDTO(savedTeam, List.of(user));
    }

    @Transactional(readOnly = true)
    public List<TeamSummaryDTO> listTeams() {
        return teamRepository.findAllTeamSummaries(MAX_MEMBERS);
    }

    @Transactional(readOnly = true)
    public TeamDetailDTO getTeamById(Long teamId) {
        Team team = getTeamOrThrow(teamId);
        List<User> members = userRepository.findByTeamIdOrderByTeamJoinedAtAscIdAsc(team.getId());
        return toDetailDTO(team, members);
    }

    @Transactional(readOnly = true)
    public Optional<TeamDetailDTO> getMyTeam(String username) {
        User user = getUserOrThrow(username);
        if (user.getTeam() == null) {
            return Optional.empty();
        }
        Team team = user.getTeam();
        List<User> members = userRepository.findByTeamIdOrderByTeamJoinedAtAscIdAsc(team.getId());
        return Optional.of(toDetailDTO(team, members));
    }

    @Transactional
    public TeamInvitationDTO invitePlayer(String leaderUsername, Long teamId, String rawTargetUsername) {
        User leader = getUserOrThrow(leaderUsername);
        Team team = getTeamWithLockOrThrow(teamId);
        assertIsLeader(team, leader, "Seul le chef d'équipe peut inviter un joueur");

        if (rawTargetUsername == null || rawTargetUsername.isBlank()) {
            throw new IllegalArgumentException("Le nom du joueur à inviter est requis");
        }

        User target = userRepository.findByUsername(rawTargetUsername.trim())
                .orElseThrow(() -> new NoSuchElementException("Joueur introuvable"));

        if (target.getId().equals(leader.getId())) {
            throw new IllegalArgumentException("Vous ne pouvez pas vous inviter vous-même");
        }

        if (target.getTeam() != null) {
            throw new IllegalStateException("Ce joueur appartient déjà à une équipe");
        }

        if (userRepository.countByTeamId(team.getId()) >= MAX_MEMBERS) {
            throw new IllegalStateException("L'équipe a atteint sa taille maximale (10 membres)");
        }

        if (teamInvitationRepository.existsByTeamIdAndInvitedUserIdAndStatus(
                team.getId(), target.getId(), TeamInvitationStatus.PENDING)) {
            throw new ConflictException("Une invitation est déjà en attente pour ce joueur");
        }

        TeamInvitation invitation = new TeamInvitation();
        invitation.setTeam(team);
        invitation.setInvitedUser(target);
        invitation.setInvitedBy(leader);
        invitation.setStatus(TeamInvitationStatus.PENDING);
        invitation.setCreatedAt(LocalDateTime.now());

        TeamInvitation saved = teamInvitationRepository.save(invitation);
        return toInvitationDTO(saved);
    }

    @Transactional(readOnly = true)
    public List<TeamInvitationDTO> getMyPendingInvitations(String username) {
        User user = getUserOrThrow(username);
        return teamInvitationRepository
                .findByInvitedUserIdAndStatusOrderByCreatedAtDesc(user.getId(), TeamInvitationStatus.PENDING)
                .stream()
                .map(this::toInvitationDTO)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<TeamInvitationDTO> getTeamPendingInvitations(String leaderUsername, Long teamId) {
        User leader = getUserOrThrow(leaderUsername);
        Team team = getTeamOrThrow(teamId);
        assertIsLeader(team, leader, "Seul le chef d'équipe peut consulter les invitations de l'équipe");

        return teamInvitationRepository
                .findByTeamIdAndStatusOrderByCreatedAtDesc(team.getId(), TeamInvitationStatus.PENDING)
                .stream()
                .map(this::toInvitationDTO)
                .toList();
    }

    @Transactional
    public TeamDetailDTO acceptInvitation(String username, Long invitationId) {
        User user = getUserWithLockOrThrow(username);
        TeamInvitation invitation = teamInvitationRepository.findById(invitationId)
                .orElseThrow(() -> new NoSuchElementException("Invitation introuvable"));

        if (!invitation.getInvitedUser().getId().equals(user.getId())) {
            throw new AccessDeniedException("Cette invitation ne vous est pas destinée");
        }

        if (invitation.getStatus() != TeamInvitationStatus.PENDING) {
            throw new IllegalStateException("Cette invitation n'est plus en attente");
        }

        if (user.getTeam() != null) {
            throw new IllegalStateException("Vous appartenez déjà à une équipe");
        }

        Team team = getTeamWithLockOrThrow(invitation.getTeam().getId());
        if (user.getTeam() != null) {
            throw new IllegalStateException("Vous appartenez déjà à une équipe");
        }
        if (userRepository.countByTeamId(team.getId()) >= MAX_MEMBERS) {
            throw new IllegalStateException("L'équipe a atteint sa taille maximale (10 membres)");
        }

        user.setTeam(team);
        user.setTeamJoinedAt(LocalDateTime.now());
        userRepository.save(user);

        invitation.setStatus(TeamInvitationStatus.ACCEPTED);
        teamInvitationRepository.save(invitation);

        cancelOtherPendingInvitations(user.getId(), invitation.getId());

        List<User> members = userRepository.findByTeamIdOrderByTeamJoinedAtAscIdAsc(team.getId());
        return toDetailDTO(team, members);
    }

    @Transactional
    public void declineInvitation(String username, Long invitationId) {
        User user = getUserOrThrow(username);
        TeamInvitation invitation = teamInvitationRepository.findById(invitationId)
                .orElseThrow(() -> new NoSuchElementException("Invitation introuvable"));

        if (!invitation.getInvitedUser().getId().equals(user.getId())) {
            throw new AccessDeniedException("Cette invitation ne vous est pas destinée");
        }

        if (invitation.getStatus() != TeamInvitationStatus.PENDING) {
            throw new IllegalStateException("Cette invitation n'est plus en attente");
        }

        invitation.setStatus(TeamInvitationStatus.DECLINED);
        teamInvitationRepository.save(invitation);
    }

    @Transactional
    public void cancelInvitation(String leaderUsername, Long teamId, Long invitationId) {
        User leader = getUserOrThrow(leaderUsername);
        Team team = getTeamOrThrow(teamId);
        assertIsLeader(team, leader, "Seul le chef d'équipe peut annuler une invitation");

        TeamInvitation invitation = teamInvitationRepository.findById(invitationId)
                .orElseThrow(() -> new NoSuchElementException("Invitation introuvable"));

        if (!invitation.getTeam().getId().equals(team.getId())) {
            throw new NoSuchElementException("Invitation introuvable pour cette équipe");
        }

        if (invitation.getStatus() != TeamInvitationStatus.PENDING) {
            throw new IllegalStateException("Cette invitation n'est plus en attente");
        }

        invitation.setStatus(TeamInvitationStatus.CANCELLED);
        teamInvitationRepository.save(invitation);
    }

    @Transactional
    public void leaveTeam(String username) {
        User user = getUserWithLockOrThrow(username);
        if (user.getTeam() == null) {
            throw new IllegalStateException("Vous n'appartenez à aucune équipe");
        }

        Team team = getTeamWithLockOrThrow(user.getTeam().getId());
        if (user.getTeam() == null || !user.getTeam().getId().equals(team.getId())) {
            throw new IllegalStateException("Vous n'appartenez à aucune équipe");
        }

        List<User> members = userRepository.findByTeamIdOrderByTeamJoinedAtAscIdAsc(team.getId());

        user.setTeam(null);
        user.setTeamJoinedAt(null);
        userRepository.save(user);

        List<User> remaining = members.stream()
                .filter(member -> !member.getId().equals(user.getId()))
                .toList();

        if (remaining.isEmpty()) {
            teamInvitationRepository.deleteByTeamId(team.getId());
            teamRepository.delete(team);
        } else if (team.getLeader().getId().equals(user.getId())) {
            team.setLeader(remaining.get(0));
            teamRepository.save(team);
        }
    }

    @Transactional
    public TeamDetailDTO renameTeam(String leaderUsername, Long teamId, String rawNewName) {
        User leader = getUserOrThrow(leaderUsername);
        Team team = getTeamOrThrow(teamId);
        assertIsLeader(team, leader, "Seul le chef d'équipe peut renommer l'équipe");

        String normalizedName = validateAndNormalizeName(rawNewName);

        Optional<Team> existing = teamRepository.findByNameIgnoreCase(normalizedName);
        if (existing.isPresent() && !existing.get().getId().equals(team.getId())) {
            throw new ConflictException("Ce nom d'équipe est déjà utilisé");
        }

        team.setName(normalizedName);
        Team saved = teamRepository.save(team);

        List<User> members = userRepository.findByTeamIdOrderByTeamJoinedAtAscIdAsc(saved.getId());
        return toDetailDTO(saved, members);
    }

    @Transactional
    public void kickMember(String leaderUsername, Long teamId, String targetUsername) {
        User leader = getUserOrThrow(leaderUsername);
        Team team = getTeamOrThrow(teamId);
        assertIsLeader(team, leader, "Seul le chef d'équipe peut expulser un membre");

        if (targetUsername == null || targetUsername.isBlank()) {
            throw new IllegalArgumentException("Le nom du joueur à expulser est requis");
        }

        User target = userRepository.findByUsername(targetUsername.trim())
                .orElseThrow(() -> new NoSuchElementException("Joueur introuvable"));

        if (target.getId().equals(leader.getId())) {
            throw new IllegalArgumentException("Le chef ne peut pas s'expulser lui-même");
        }

        if (target.getTeam() == null || !target.getTeam().getId().equals(team.getId())) {
            throw new IllegalArgumentException("Ce joueur ne fait pas partie de votre équipe");
        }

        target.setTeam(null);
        target.setTeamJoinedAt(null);
        userRepository.save(target);
    }

    @Transactional
    public TeamDetailDTO transferLeadership(String leaderUsername, Long teamId, String rawNewLeaderUsername) {
        User leader = getUserOrThrow(leaderUsername);
        Team team = getTeamOrThrow(teamId);
        assertIsLeader(team, leader, "Seul le chef d'équipe peut transférer le rôle de chef");

        if (rawNewLeaderUsername == null || rawNewLeaderUsername.isBlank()) {
            throw new IllegalArgumentException("Le nom du nouveau chef est requis");
        }

        User newLeader = userRepository.findByUsername(rawNewLeaderUsername.trim())
                .orElseThrow(() -> new NoSuchElementException("Joueur introuvable"));

        if (newLeader.getId().equals(leader.getId())) {
            throw new IllegalArgumentException("Vous êtes déjà le chef de cette équipe");
        }

        if (newLeader.getTeam() == null || !newLeader.getTeam().getId().equals(team.getId())) {
            throw new IllegalArgumentException("Le nouveau chef doit être membre de l'équipe");
        }

        team.setLeader(newLeader);
        Team saved = teamRepository.save(team);

        List<User> members = userRepository.findByTeamIdOrderByTeamJoinedAtAscIdAsc(saved.getId());
        return toDetailDTO(saved, members);
    }

    @Transactional
    public void disbandTeam(String leaderUsername, Long teamId) {
        User leader = getUserWithLockOrThrow(leaderUsername);
        Team team = getTeamWithLockOrThrow(teamId);
        assertIsLeader(team, leader, "Seul le chef d'équipe peut dissoudre l'équipe");

        teamInvitationRepository.deleteByTeamId(team.getId());

        List<User> members = userRepository.findByTeamIdOrderByTeamJoinedAtAscIdAsc(team.getId());
        for (User member : members) {
            member.setTeam(null);
            member.setTeamJoinedAt(null);
        }
        userRepository.saveAll(members);

        teamRepository.delete(team);
    }

    private String validateAndNormalizeName(String rawName) {
        if (rawName == null) {
            throw new IllegalArgumentException("Le nom d'équipe est requis");
        }
        for (int i = 0; i < rawName.length(); i++) {
            char c = rawName.charAt(i);
            if (c < 0x20 || c == 0x7F) {
                throw new IllegalArgumentException("Le nom d'équipe contient des caractères non autorisés");
            }
        }
        String trimmed = rawName.trim();
        if (trimmed.length() < MIN_NAME_LENGTH || trimmed.length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("Le nom d'équipe doit contenir entre 3 et 30 caractères");
        }
        return trimmed;
    }

    private User getUserOrThrow(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new NoSuchElementException("Utilisateur non trouvé"));
    }

    private User getUserWithLockOrThrow(String username) {
        return userRepository.findByUsernameWithLock(username)
                .orElseThrow(() -> new NoSuchElementException("Utilisateur non trouvé"));
    }

    private Team getTeamOrThrow(Long teamId) {
        return teamRepository.findById(teamId)
                .orElseThrow(() -> new NoSuchElementException("Équipe introuvable"));
    }

    private Team getTeamWithLockOrThrow(Long teamId) {
        return teamRepository.findByIdWithLock(teamId)
                .orElseThrow(() -> new NoSuchElementException("Équipe introuvable"));
    }

    private void assertIsLeader(Team team, User user, String message) {
        if (team.getLeader() == null || !team.getLeader().getId().equals(user.getId())) {
            throw new AccessDeniedException(message);
        }
    }

    private void cancelOtherPendingInvitations(Long userId, Long acceptedInvitationId) {
        List<TeamInvitation> pending = teamInvitationRepository
                .findByInvitedUserIdAndStatusOrderByCreatedAtDesc(userId, TeamInvitationStatus.PENDING);
        for (TeamInvitation inv : pending) {
            if (acceptedInvitationId == null || !inv.getId().equals(acceptedInvitationId)) {
                inv.setStatus(TeamInvitationStatus.CANCELLED);
            }
        }
        if (!pending.isEmpty()) {
            teamInvitationRepository.saveAll(pending);
        }
    }

    private TeamDetailDTO toDetailDTO(Team team, List<User> members) {
        List<TeamMemberDTO> memberDTOs = members.stream()
                .map(member -> new TeamMemberDTO(
                        member.getUsername(),
                        team.getLeader() != null && team.getLeader().getId().equals(member.getId())
                                ? ROLE_LEADER
                                : ROLE_MEMBER,
                        member.getTeamJoinedAt()
                ))
                .toList();

        return new TeamDetailDTO(
                team.getId(),
                team.getName(),
                team.getLeader().getUsername(),
                MAX_MEMBERS,
                team.getCreatedAt(),
                memberDTOs
        );
    }

    private TeamInvitationDTO toInvitationDTO(TeamInvitation invitation) {
        return new TeamInvitationDTO(
                invitation.getId(),
                invitation.getTeam().getId(),
                invitation.getTeam().getName(),
                invitation.getInvitedUser().getUsername(),
                invitation.getInvitedBy().getUsername(),
                invitation.getStatus().name(),
                invitation.getCreatedAt()
        );
    }
}
