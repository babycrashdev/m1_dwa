package com.example.m1dwa.dto;

import com.example.m1dwa.model.Biome;

import java.time.LocalDateTime;

public record PixelDTO(
        int x,
        int y,
        String color,
        long price,
        String ownerName,
        LocalDateTime lastModifiedAt,
        Biome biome,
        boolean isCapital,
        boolean free
) {
    public PixelDTO(
            int x,
            int y,
            String color,
            long price,
            String ownerName,
            LocalDateTime lastModifiedAt,
            Biome biome,
            boolean isCapital
    ) {
        this(x, y, color, price, ownerName, lastModifiedAt, biome, isCapital, false);
    }
}
