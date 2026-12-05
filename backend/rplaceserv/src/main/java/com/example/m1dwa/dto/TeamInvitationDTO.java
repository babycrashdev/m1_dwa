package com.example.m1dwa.dto;

import java.time.LocalDateTime;

public record TeamInvitationDTO(
        Long id,
        Long teamId,
        String teamName,
        String invitedUsername,
        String invitedByUsername,
        String status,
        LocalDateTime createdAt
) {
}
