package com.example.m1dwa.model;

public enum Biome {
    PLAINE,
    FORET,
    DESERT,
    GLACE,
    MONTAGNE,
    MER;

    public long getCostMultiplier() {
        return switch (this) {
            case MONTAGNE -> 2L;
            case MER -> 3L;
            default -> 1L;
        };
    }
}
