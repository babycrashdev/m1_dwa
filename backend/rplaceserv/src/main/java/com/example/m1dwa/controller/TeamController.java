package com.example.m1dwa.controller;

import com.example.m1dwa.dto.*;
import com.example.m1dwa.service.TeamService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/teams")
public class TeamController {

    @Autowired
    private TeamService teamService;

    @PostMapping
    public ResponseEntity<TeamDetailDTO> createTeam(@RequestBody TeamCreateRequest request, Authentication authentication) {
        TeamDetailDTO created = teamService.createTeam(authentication.getName(), request != null ? request.name() : null);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    public ResponseEntity<List<TeamSummaryDTO>> listTeams() {
        return ResponseEntity.ok(teamService.listTeams());
    }

    @GetMapping("/me")
    public ResponseEntity<TeamDetailDTO> getMyTeam(Authentication authentication) {
        return teamService.getMyTeam(authentication.getName())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/{teamId}")
    public ResponseEntity<TeamDetailDTO> getTeamById(@PathVariable Long teamId) {
        return ResponseEntity.ok(teamService.getTeamById(teamId));
    }

    @PutMapping("/{teamId}/name")
    public ResponseEntity<TeamDetailDTO> renameTeam(
            @PathVariable Long teamId,
            @RequestBody TeamRenameRequest request,
            Authentication authentication) {
        TeamDetailDTO updated = teamService.renameTeam(
                authentication.getName(),
                teamId,
                request != null ? request.name() : null
        );
        return ResponseEntity.ok(updated);
    }

    @DeleteMapping("/{teamId}")
    public ResponseEntity<Void> disbandTeam(@PathVariable Long teamId, Authentication authentication) {
        teamService.disbandTeam(authentication.getName(), teamId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/leave")
    public ResponseEntity<Void> leaveTeam(Authentication authentication) {
        teamService.leaveTeam(authentication.getName());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{teamId}/members/{username}")
    public ResponseEntity<Void> kickMember(
            @PathVariable Long teamId,
            @PathVariable String username,
            Authentication authentication) {
        teamService.kickMember(authentication.getName(), teamId, username);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{teamId}/transfer-leadership")
    public ResponseEntity<TeamDetailDTO> transferLeadership(
            @PathVariable Long teamId,
            @RequestBody TeamTransferRequest request,
            Authentication authentication) {
        TeamDetailDTO updated = teamService.transferLeadership(
                authentication.getName(),
                teamId,
                request != null ? request.newLeaderUsername() : null
        );
        return ResponseEntity.ok(updated);
    }

    @PostMapping("/{teamId}/invitations")
    public ResponseEntity<TeamInvitationDTO> invitePlayer(
            @PathVariable Long teamId,
            @RequestBody TeamInviteRequest request,
            Authentication authentication) {
        TeamInvitationDTO invitation = teamService.invitePlayer(
                authentication.getName(),
                teamId,
                request != null ? request.username() : null
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(invitation);
    }

    @GetMapping("/{teamId}/invitations")
    public ResponseEntity<List<TeamInvitationDTO>> getTeamPendingInvitations(
            @PathVariable Long teamId,
            Authentication authentication) {
        return ResponseEntity.ok(teamService.getTeamPendingInvitations(authentication.getName(), teamId));
    }

    @DeleteMapping("/{teamId}/invitations/{invitationId}")
    public ResponseEntity<Void> cancelInvitation(
            @PathVariable Long teamId,
            @PathVariable Long invitationId,
            Authentication authentication) {
        teamService.cancelInvitation(authentication.getName(), teamId, invitationId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/invitations")
    public ResponseEntity<List<TeamInvitationDTO>> getMyPendingInvitations(Authentication authentication) {
        return ResponseEntity.ok(teamService.getMyPendingInvitations(authentication.getName()));
    }

    @PostMapping("/invitations/{invitationId}/accept")
    public ResponseEntity<TeamDetailDTO> acceptInvitation(
            @PathVariable Long invitationId,
            Authentication authentication) {
        return ResponseEntity.ok(teamService.acceptInvitation(authentication.getName(), invitationId));
    }

    @PostMapping("/invitations/{invitationId}/decline")
    public ResponseEntity<Void> declineInvitation(
            @PathVariable Long invitationId,
            Authentication authentication) {
        teamService.declineInvitation(authentication.getName(), invitationId);
        return ResponseEntity.noContent().build();
    }
}
