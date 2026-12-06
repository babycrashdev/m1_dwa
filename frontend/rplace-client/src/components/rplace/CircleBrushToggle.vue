<template>
  <div class="brush-container circle-brush-container">
    <button 
      @click="toggle" 
      class="brush-toggle-btn"
      :class="{ 'active': isActive, 'disabled': !hasCapital }"
      :disabled="!hasCapital"
      :title="hasCapital ? 'Pinceau Circulaire' : 'Posez d\'abord votre Capitale (1 pixel)'"
    >
      <div class="brush-content">
        <div class="pixel-grid-icon">
          <div class="pixel--hidden"></div><div class="pixel"></div><div class="pixel--hidden"></div>
          <div class="pixel"></div><div class="pixel"></div><div class="pixel"></div>
          <div class="pixel--hidden"></div><div class="pixel"></div><div class="pixel--hidden"></div>
        </div>
      </div>
    </button>
  </div>
</template>

<script setup lang="ts">
import { useBrushToggle } from '../../scripts/rplace/brushToggle';

const { isActive, hasCapital, toggle } = useBrushToggle('circle');
</script>

<style src="../../styles/rplace/brushToggle.css" scoped></style>
