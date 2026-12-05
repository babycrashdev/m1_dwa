package com.example.m1dwa.service;

import com.example.m1dwa.model.Biome;

/**
 * Générateur déterministe de biomes 2D basé sur un bruit Value Noise multi-octaves.
 * Produit des régions naturelles (mers, montagnes, zones polaires, déserts, forêts, plaines).
 */
public final class BiomeGenerator {

    private BiomeGenerator() {
    }

    public static Biome generateBiome(int x, int y, int gridSize, long seed) {
        double safeSize = Math.max(1, gridSize);
        double nx = x / safeSize;
        double ny = y / safeSize;

        // Deux champs de bruit indépendants (altitude & humidité/température)
        double elevation = fbm(x * 0.065, y * 0.065, seed);
        double moisture = fbm(x * 0.075 + 31.7, y * 0.075 + 17.3, seed ^ 0x9E3779B97F4A7C15L);
        double temperatureNoise = fbm(x * 0.055 + 11.1, y * 0.055 + 47.9, seed ^ 0xBF58476D1CE4E5B9L);

        // Gradient polaire doux aux extrémités Nord/Sud combiné au bruit de température
        double polarFactor = Math.abs(ny - 0.5) * 2.0; // 0 à l'équateur, 1 aux pôles
        double temperature = (1.0 - polarFactor * 0.65) * 0.65 + temperatureNoise * 0.35;

        if (elevation < 0.36) {
            return Biome.MER;
        }
        if (elevation > 0.72) {
            return Biome.MONTAGNE;
        }
        if (temperature < 0.33 || (polarFactor > 0.82 && elevation >= 0.36)) {
            return Biome.GLACE;
        }
        if (temperature > 0.56 && moisture < 0.45) {
            return Biome.DESERT;
        }
        if (moisture > 0.50) {
            return Biome.FORET;
        }
        return Biome.PLAINE;
    }

    private static double fbm(double x, double y, long seed) {
        double total = 0.0;
        double amplitude = 1.0;
        double frequency = 1.0;
        double maxAmplitude = 0.0;

        for (int octave = 0; octave < 3; octave++) {
            total += valueNoise(x * frequency, y * frequency, seed + octave * 1013L) * amplitude;
            maxAmplitude += amplitude;
            amplitude *= 0.5;
            frequency *= 2.0;
        }
        return total / maxAmplitude;
    }

    private static double valueNoise(double x, double y, long seed) {
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        int x1 = x0 + 1;
        int y1 = y0 + 1;

        double sx = fade(x - x0);
        double sy = fade(y - y0);

        double n00 = hashToUnit(x0, y0, seed);
        double n10 = hashToUnit(x1, y0, seed);
        double n01 = hashToUnit(x0, y1, seed);
        double n11 = hashToUnit(x1, y1, seed);

        double ix0 = lerp(n00, n10, sx);
        double ix1 = lerp(n01, n11, sx);
        return lerp(ix0, ix1, sy);
    }

    private static double fade(double t) {
        return t * t * t * (t * (t * 6.0 - 15.0) + 10.0);
    }

    private static double lerp(double a, double b, double t) {
        return a + t * (b - a);
    }

    private static double hashToUnit(int x, int y, long seed) {
        long h = seed;
        h ^= x * 0x9E3779B97F4A7C15L;
        h ^= y * 0xC2B2AE3D27D4EB4FL;
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        h ^= (h >>> 31);
        return ((h >>> 11) & ((1L << 53) - 1)) / (double) (1L << 53);
    }
}
