package com.example.m1dwa.dto;

public record StructureDTO(
        Long id,
        String ownerName,
        String buildingType,
        int x,
        int y,
        int size,
        int hp,
        int maxHp,
        Long slotId
) {
}
