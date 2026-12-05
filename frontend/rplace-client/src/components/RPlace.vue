<template>
  <div class="rplace-container">
    <RPlaceBoard v-if="store.gridSize > 0" />
    <div v-if="store.gridSize > 0" class="rplace-ui">
      <CooldownTimer />
    </div>

    <div class="area-scoreboard" :class="{ 'is-open': isScoreboardOpen }">
        <Scoreboard v-if="isScoreboardOpen" @close="isScoreboardOpen = false" />
        <ScoreboardPreview v-else @open="isScoreboardOpen = true" />
    </div>

    <div v-if="authStore.isAuthenticated" class="area-chat">
      <ChatPanel />
    </div>
  </div>
</template>


<script setup lang="ts">
import { ref } from 'vue';
import { useRPlace } from '../scripts/rplace';
import { useAuthStore } from '../stores/auth';
import RPlaceBoard from './rplace/RPlaceBoard.vue';
import CooldownTimer from './rplace/CooldownTimer.vue';
import Scoreboard from './rplace/Scoreboard.vue';
import ScoreboardPreview from './rplace/ScoreboardPreview.vue';
import ChatPanel from './rplace/ChatPanel.vue';

const { store } = useRPlace();
const authStore = useAuthStore();
const isScoreboardOpen = ref(false);
</script>

<style src="../styles/rplace.css" scoped></style>
