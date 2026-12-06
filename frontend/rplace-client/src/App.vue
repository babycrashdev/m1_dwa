<template>
  <div class="app-container">
    <LoadingScreen />
    <Profile />

    <div v-if="!showAuth" class="nav-container" :class="{ 'nav-container--guest': !authStore.isAuthenticated }">
      <div class="nav-controls">
        <button 
          @click="switchView(currentView === 'grid' ? 'clicker' : 'grid')" 
          class="view-toggle-btn"
          :title="currentView === 'grid' ? 'Aller au Clicker' : 'Retour à la Carte'"
        >
          <svg v-if="currentView === 'grid'" width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
            <path d="m3 9 9-7 9 7v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/>
            <polyline points="9 22 9 12 15 12 15 22"/>
          </svg>
          <svg v-else width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
            <rect x="3" y="3" width="18" height="18" rx="2" ry="2"/>
            <line x1="3" y1="9" x2="21" y2="9"/>
            <line x1="3" y1="15" x2="21" y2="15"/>
            <line x1="9" y1="3" x2="9" y2="21"/>
            <line x1="15" y1="3" x2="15" y2="21"/>
          </svg>
        </button>

        <button 
          @click="handleStatsClick" 
          class="view-toggle-btn stats-toggle-btn"
          title="Mes Statistiques"
        >
          <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
            <line x1="18" y1="20" x2="18" y2="10"></line>
            <line x1="12" y1="20" x2="12" y2="4"></line>
            <line x1="6" y1="20" x2="6" y2="14"></line>
          </svg>
        </button>

        <button
          @click="openTeamModal"
          class="view-toggle-btn team-toggle-btn"
          title="Mon Équipe"
        >
          <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
            <path d="M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2"></path>
            <circle cx="9" cy="7" r="4"></circle>
            <path d="M23 21v-2a4 4 0 0 0-3-3.87"></path>
            <path d="M16 3.13a4 4 0 0 1 0 7.75"></path>
          </svg>
        </button>
      </div>
      <Rules default-tab="rplace" />
    </div>

    <main class="content-wrapper">
      <div v-if="currentView === 'grid'" class="hero-section">
        <RPlace />
      </div>

      <div v-if="currentView === 'clicker'" class="game-section">
        <Clicker />
      </div>
    </main>
 

    <Transition name="slide-fade">
      <div v-if="rplaceStore.soldePannelMessage" class="solde_pannel">
        {{ rplaceStore.soldePannelMessage }}
      </div>
    </Transition>

    <div v-if="currentView === 'grid' && !showAuth && (authStore.isAuthenticated || rplaceStore.hoveredPixelData)" class="rplace-controls">
      <InfoPixel />

      <template v-if="authStore.isAuthenticated">
        <div class="main-actions">
          <div class="tools-row">
            <PipetteToggle />
            <CircleBrushToggle />
            <BrushToggle />
          </div>
          <ColorPalette />
        </div>
        <BrushPanel />
      </template>
    </div>

    <footer class="footer">
    </footer>

    <ColorBuyModal />
    <StatsModal 
      v-if="showStatsModal" 
      :username="statsUsername" 
      @close="closeStats" 
    />
    <TeamModal
      v-if="showTeamModal"
      @close="closeTeamModal"
    />
  </div>
</template>

<script setup lang="ts">
  import Register from './components/Register.vue';
  import RPlace from './components/RPlace.vue';
  import Profile from './components/common/Profile.vue';
  import Clicker from './components/Clicker.vue';
  import LoadingScreen from './components/common/LoadingScreen.vue';
  import BrushToggle from './components/rplace/BrushToggle.vue';
  import CircleBrushToggle from './components/rplace/CircleBrushToggle.vue';
  import ColorPalette from './components/rplace/ColorPalette.vue';
  import BrushPanel from './components/rplace/BrushPanel.vue';
  import InfoPixel from './components/rplace/InfoPixel.vue';
  import PipetteToggle from './components/rplace/PipetteToggle.vue';
  import ColorBuyModal from './components/rplace/ColorBuyModal.vue';
  import Rules from './components/Rules.vue';
  import StatsModal from './components/common/StatsModal.vue';
  import TeamModal from './components/common/TeamModal.vue';
  import { useApp } from './scripts/app';
  import { useAuthStore } from './stores/auth';
  import { useRPlaceStore } from './stores/rplace';
  import { useStatsStore } from './stores/stats';
  import { onMounted, watch, provide } from 'vue';

  const { 
    showAuth, 
    currentView, 
    switchView, 
    showStatsModal, 
    statsUsername, 
    openStats, 
    closeStats,
    showTeamModal,
    openTeamModal,
    closeTeamModal
  } = useApp();

  provide('openStats', openStats);

  const handleStatsClick = () => {
    if (!authStore.isAuthenticated) {
      showAuth.value = true;
    } else if (authStore.user?.username) {
      openStats(authStore.user.username);
    }
  };

  const authStore = useAuthStore();
  const rplaceStore = useRPlaceStore();

  onMounted(() => {
    rplaceStore.connectWebSocket();
  });

  watch(() => authStore.isAuthenticated, (isAuth) => {
    if (isAuth) {
      const statsStore = useStatsStore();
      statsStore.fetchMyStats();
    }
    
    if (rplaceStore.stompClient) {
      rplaceStore.disconnectWebSocket();
    }
    rplaceStore.connectWebSocket();
  });

  const formatDate = (dateStr: string) => {
    if (!dateStr) return '';
    const date = new Date(dateStr);
    return date.toLocaleString('fr-FR', {
      hour: '2-digit',
      minute: '2-digit',
      day: '2-digit',
      month: '2-digit'
    });
  };
</script>

<style src="./styles/main.css"></style>
<style src="./styles/rplace/colorPanel.css" scoped></style>
<style src="./styles/rplace/solde_pannel.css" scoped></style>

