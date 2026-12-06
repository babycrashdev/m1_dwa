package com.example.m1dwa.dto;

import java.time.Instant;

public record ChatMessageDTO(String username, String content, Instant timestamp) {
}
