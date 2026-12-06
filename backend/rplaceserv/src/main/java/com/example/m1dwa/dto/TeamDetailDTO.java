package com.example.m1dwa.dto;

import java.time.LocalDateTime;
import java.util.List;

public record TeamDetailDTO(
        Long id,
        String name,
        String leaderUsername,
        int maxMembers,
        LocalDateTime createdAt,
        List<TeamMemberDTO> members
) {
}
