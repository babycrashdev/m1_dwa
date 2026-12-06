package com.example.m1dwa.repository;

import com.example.m1dwa.model.TeamInvitation;
import com.example.m1dwa.model.TeamInvitationStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TeamInvitationRepository extends JpaRepository<TeamInvitation, Long> {
    boolean existsByTeamIdAndInvitedUserIdAndStatus(Long teamId, Long invitedUserId, TeamInvitationStatus status);

    @EntityGraph(attributePaths = {"team", "invitedUser", "invitedBy"})
    List<TeamInvitation> findByInvitedUserIdAndStatusOrderByCreatedAtDesc(Long invitedUserId, TeamInvitationStatus status);

    @EntityGraph(attributePaths = {"team", "invitedUser", "invitedBy"})
    List<TeamInvitation> findByTeamIdAndStatusOrderByCreatedAtDesc(Long teamId, TeamInvitationStatus status);

    void deleteByTeamId(Long teamId);
}
