<template>
  <Transition name="fade">
    <div v-if="rplaceStore.hoveredPixelData" class="pixel-info-box">
      <div class="tooltip-header">
        <div class="color-preview" :style="{ backgroundColor: previewColor }"></div>
        <span class="coordinates">({{ rplaceStore.hoveredPixelData.x }}, {{ rplaceStore.hoveredPixelData.y }})</span>
        <span v-if="rplaceStore.hoveredPixelData.isCapital" class="capital-badge" title="Capitale">👑 Capitale</span>
      </div>
      
      <div class="tooltip-body">
        <div v-if="hoveredStructure" class="info-row">
          <span class="label">Bâtiment</span>
          <span class="value">{{ hoveredStructure.buildingType }} ({{ hoveredStructure.hp }}/{{ hoveredStructure.maxHp }} PV)</span>
        </div>
        <div class="info-row">
          <span class="label">Biome</span>
          <span class="value biome-value">
            <span class="biome-dot" :style="{ backgroundColor: biomeMeta.color }"></span>
            {{ biomeMeta.label }}
            <span v-if="biomeMeta.multiplier > 1" class="multiplier-badge">×{{ biomeMeta.multiplier }}</span>
          </span>
        </div>
        <div class="info-row">
          <span class="label">Propriétaire</span>
          <span class="value">{{ rplaceStore.hoveredPixelData.ownerName || 'Neutre' }}</span>
        </div>
        <div class="info-row">
          <span class="label">Prix</span>
          <span class="value highlight">✨ {{ formatNumber(effectivePrice) }}</span>
        </div>
      </div>
    </div>
  </Transition>
</template>

<script setup lang="ts">
import { computed } from 'vue';
import { useAuthStore } from '../../stores/auth';
import { useRPlaceStore } from '../../stores/rplace';
import { useStructuresStore } from '../../stores/rplace/structures';
import { formatNumber } from '../../scripts/common/formatNumber';
import { getBiomeMeta, getEffectivePixelPrice } from '../../scripts/rplace/biomes';

const authStore = useAuthStore();
const rplaceStore = useRPlaceStore();
const structuresStore = useStructuresStore();

const hoveredStructure = computed(() => {
  const p = rplaceStore.hoveredPixelData;
  if (!p) return undefined;
  return structuresStore.getStructureAtPixel(p.x, p.y);
});

const biomeMeta = computed(() => getBiomeMeta(rplaceStore.hoveredPixelData?.biome));

const effectivePrice = computed(() =>
  getEffectivePixelPrice(
    rplaceStore.hoveredPixelData,
    rplaceStore.initialPrice,
    structuresStore.structures,
    authStore.user?.username
  )
);

const previewColor = computed(() => {
  const pixel = rplaceStore.hoveredPixelData;
  if (!pixel) return '#FFFFFF';
  return pixel.ownerName ? pixel.color : biomeMeta.value.color;
});
</script>

<style src="../../styles/rplace/infoPixel.css" scoped></style>
