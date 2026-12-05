package com.example.m1dwa;

import com.example.m1dwa.model.Biome;
import com.example.m1dwa.service.BiomeGenerator;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class BiomeGeneratorTest {

    @Test
    void shouldGenerateAllSixBiomesDeterministicallyForSeed42() {
        int gridSize = 100;
        long seed = 42L;
        Set<Biome> seen = EnumSet.noneOf(Biome.class);

        for (int x = 0; x < gridSize; x++) {
            for (int y = 0; y < gridSize; y++) {
                Biome b1 = BiomeGenerator.generateBiome(x, y, gridSize, seed);
                Biome b2 = BiomeGenerator.generateBiome(x, y, gridSize, seed);
                assertThat(b1).isEqualTo(b2);
                seen.add(b1);
            }
        }

        assertThat(seen).containsExactlyInAnyOrder(Biome.values());
    }

    @Test
    void shouldReturnExpectedCostMultipliers() {
        assertThat(Biome.PLAINE.getCostMultiplier()).isEqualTo(1L);
        assertThat(Biome.FORET.getCostMultiplier()).isEqualTo(1L);
        assertThat(Biome.DESERT.getCostMultiplier()).isEqualTo(1L);
        assertThat(Biome.GLACE.getCostMultiplier()).isEqualTo(1L);
        assertThat(Biome.MONTAGNE.getCostMultiplier()).isEqualTo(2L);
        assertThat(Biome.MER.getCostMultiplier()).isEqualTo(3L);
    }
}
