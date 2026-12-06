package com.example.m1dwa.dto;

import java.time.LocalDateTime;

public record TeamMemberDTO(String username, String role, LocalDateTime joinedAt) {
}
