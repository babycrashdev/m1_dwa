package com.example.m1dwa.dto;

import java.time.Instant;

public record ChatErrorDTO(String code, String message, Instant timestamp) {
}
