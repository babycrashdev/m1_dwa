<template>
  <Teleport to="body">
    <div class="modal-overlay" @click.self="$emit('close')">
      <div class="team-modal" @mousedown.stop @keydown.stop>
      <div class="team-modal__header">
        <div class="header-title">
          <div class="team-avatar">🛡️</div>
          <div class="header-info">
            <h2>{{ teamStore.myTeam ? teamStore.myTeam.name : 'Équipes' }}</h2>
            <span class="subtitle">
              {{ teamStore.myTeam ? (teamStore.isLeader ? 'Chef d\'équipe' : 'Membre') : 'Aucune équipe' }}
            </span>
          </div>
        </div>
        <button class="close-btn" @click="$emit('close')">&times;</button>
      </div>

      <div class="team-modal__tabs">
        <button
          class="tab-btn"
          :class="{ 'tab-btn--active': activeTab === 'my-team' }"
          @click="activeTab = 'my-team'"
        >
          🛡️ Mon équipe
        </button>
        <button
          class="tab-btn"
          :class="{ 'tab-btn--active': activeTab === 'invitations' }"
          @click="activeTab = 'invitations'"
        >
          ✉️ Invitations
          <span v-if="teamStore.pendingInvitations.length > 0" class="badge-count">
            {{ teamStore.pendingInvitations.length }}
          </span>
        </button>
        <button
          class="tab-btn"
          :class="{ 'tab-btn--active': activeTab === 'all-teams' }"
          @click="activeTab = 'all-teams'"
        >
          🌍 Équipes ({{ teamStore.teams.length }})
        </button>
      </div>

      <div class="team-modal__body">
        <div v-if="teamStore.error" class="alert alert--error">{{ teamStore.error }}</div>
        <div v-if="teamStore.successMessage" class="alert alert--success">{{ teamStore.successMessage }}</div>

        <div v-if="teamStore.loading" class="empty-state">
          Chargement des données d'équipe...
        </div>

        <!-- TAB 1: MON ÉQUIPE -->
        <template v-else-if="activeTab === 'my-team'">
          <div v-if="!teamStore.myTeam" class="section-card">
            <div class="section-header">
              <h3 class="section-title">Créer une équipe</h3>
              <span class="section-meta">Coût : 500 ✨ (Solde : {{ gameStore.money }} ✨)</span>
            </div>
            <p class="hint-text">
              Choisis un nom unique de 3 à 30 caractères. Tu deviendras chef d'équipe et pourras inviter jusqu'à 9 autres joueurs.
            </p>
            <form class="inline-form" @submit.prevent="handleCreate">
              <input
                v-model="newTeamName"
                type="text"
                class="team-input"
                placeholder="Nom de l'équipe (3–30 car.)"
                maxlength="30"
                :disabled="teamStore.submitting"
              />
              <button type="submit" class="btn btn--primary" :disabled="teamStore.submitting">
                Créer (500 ✨)
              </button>
            </form>
          </div>

          <template v-else>
            <!-- Liste des membres -->
            <div class="section-card">
              <div class="section-header">
                <h3 class="section-title">Membres</h3>
                <span class="section-meta">
                  {{ teamStore.myTeam.members.length }} / {{ teamStore.myTeam.maxMembers }}
                </span>
              </div>

              <div class="list-stack">
                <div v-for="member in teamStore.myTeam.members" :key="member.username" class="list-row">
                  <div class="row-main">
                    <span class="row-title">
                      {{ member.username }}
                      <span v-if="member.role === 'LEADER'" class="role-pill">👑 Chef</span>
                    </span>
                  </div>

                  <div
                    v-if="teamStore.isLeader && member.username !== authStore.user?.username"
                    class="row-actions"
                  >
                    <button
                      class="btn btn--secondary btn--sm"
                      :disabled="teamStore.submitting"
                      @click="handleTransfer(member.username)"
                    >
                      Nommer chef
                    </button>
                    <button
                      class="btn btn--danger btn--sm"
                      :disabled="teamStore.submitting"
                      @click="handleKick(member.username)"
                    >
                      Expulser
                    </button>
                  </div>
                </div>
              </div>
            </div>

            <!-- Panneau du chef -->
            <div v-if="teamStore.isLeader" class="section-card">
              <h3 class="section-title">Gestion du chef</h3>

              <form class="inline-form" @submit.prevent="handleInvite">
                <input
                  v-model="inviteUsername"
                  type="text"
                  class="team-input"
                  placeholder="Pseudo du joueur à inviter"
                  :disabled="teamStore.submitting"
                />
                <button type="submit" class="btn btn--primary" :disabled="teamStore.submitting">
                  Inviter
                </button>
              </form>

              <div v-if="teamStore.teamPendingInvitations.length > 0" class="list-stack">
                <span class="section-meta">Invitations en attente :</span>
                <div
                  v-for="inv in teamStore.teamPendingInvitations"
                  :key="inv.id"
                  class="list-row"
                >
                  <div class="row-main">
                    <span class="row-title">{{ inv.invitedUsername }}</span>
                    <span class="row-sub">En attente de réponse</span>
                  </div>
                  <button
                    class="btn btn--secondary btn--sm"
                    :disabled="teamStore.submitting"
                    @click="teamStore.cancelInvitation(inv.id)"
                  >
                    Annuler
                  </button>
                </div>
              </div>

              <form class="inline-form" @submit.prevent="handleRename">
                <input
                  v-model="renameValue"
                  type="text"
                  class="team-input"
                  placeholder="Nouveau nom d'équipe (3–30 car.)"
                  maxlength="30"
                  :disabled="teamStore.submitting"
                />
                <button type="submit" class="btn btn--secondary" :disabled="teamStore.submitting">
                  Renommer
                </button>
              </form>
            </div>

            <!-- Actions de sortie / dissolution -->
            <div class="footer-actions">
              <button
                class="btn btn--secondary"
                :disabled="teamStore.submitting"
                @click="handleLeave"
              >
                Quitter l'équipe
              </button>
              <button
                v-if="teamStore.isLeader"
                class="btn btn--danger"
                :disabled="teamStore.submitting"
                @click="handleDisband"
              >
                Dissoudre l'équipe
              </button>
            </div>
          </template>
        </template>

        <!-- TAB 2: INVITATIONS REÇUES -->
        <template v-else-if="activeTab === 'invitations'">
          <div v-if="teamStore.pendingInvitations.length === 0" class="empty-state">
            Aucune invitation en attente.
          </div>
          <div v-else class="list-stack">
            <div v-for="inv in teamStore.pendingInvitations" :key="inv.id" class="list-row">
              <div class="row-main">
                <span class="row-title">{{ inv.teamName }}</span>
                <span class="row-sub">Invité par {{ inv.invitedByUsername }}</span>
              </div>
              <div class="row-actions">
                <button
                  class="btn btn--success btn--sm"
                  :disabled="teamStore.submitting"
                  @click="handleAccept(inv.id)"
                >
                  Accepter
                </button>
                <button
                  class="btn btn--danger btn--sm"
                  :disabled="teamStore.submitting"
                  @click="teamStore.declineInvitation(inv.id)"
                >
                  Refuser
                </button>
              </div>
            </div>
          </div>
        </template>

        <!-- TAB 3: TOUTES LES ÉQUIPES -->
        <template v-else>
          <div v-if="teamStore.teams.length === 0" class="empty-state">
            Aucune équipe créée pour le moment.
          </div>
          <div v-else class="list-stack">
            <div v-for="team in teamStore.teams" :key="team.id" class="list-row">
              <div class="row-main">
                <span class="row-title">{{ team.name }}</span>
                <span class="row-sub">Chef : {{ team.leaderUsername }}</span>
              </div>
              <span class="section-meta">{{ team.memberCount }} / {{ team.maxMembers }}</span>
            </div>
          </div>
        </template>
      </div>
    </div>
  </div>
  </Teleport>
</template>

<script setup lang="ts">
import { ref, onMounted, onUnmounted } from 'vue';
import { useTeamStore } from '../../stores/team';
import { useAuthStore } from '../../stores/auth';
import { useGameStore } from '../../stores/clicker/game';

const emit = defineEmits<{
  (e: 'close'): void;
}>();

const teamStore = useTeamStore();
const authStore = useAuthStore();
const gameStore = useGameStore();

const activeTab = ref<'my-team' | 'invitations' | 'all-teams'>('my-team');
const newTeamName = ref('');
const inviteUsername = ref('');
const renameValue = ref('');

function handleKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape') {
    emit('close');
  }
}

onMounted(async () => {
  window.addEventListener('keydown', handleKeydown);
  teamStore.clearMessages();
  await teamStore.refreshAll();
  if (teamStore.myTeam) {
    renameValue.value = teamStore.myTeam.name;
  }
});

onUnmounted(() => {
  window.removeEventListener('keydown', handleKeydown);
});

async function handleCreate() {
  const ok = await teamStore.createTeam(newTeamName.value);
  if (ok) {
    newTeamName.value = '';
    renameValue.value = teamStore.myTeam?.name || '';
  }
}

async function handleInvite() {
  const ok = await teamStore.invitePlayer(inviteUsername.value);
  if (ok) {
    inviteUsername.value = '';
  }
}

async function handleRename() {
  const ok = await teamStore.renameTeam(renameValue.value);
  if (ok && teamStore.myTeam) {
    renameValue.value = teamStore.myTeam.name;
  }
}

async function handleAccept(invitationId: number) {
  const ok = await teamStore.acceptInvitation(invitationId);
  if (ok) {
    activeTab.value = 'my-team';
    renameValue.value = teamStore.myTeam?.name || '';
  }
}

async function handleKick(username: string) {
  await teamStore.kickMember(username);
}

async function handleTransfer(username: string) {
  if (!window.confirm(`Nommer ${username} comme nouveau chef d'équipe ? Tu perdras le rôle de chef.`)) {
    return;
  }
  await teamStore.transferLeadership(username);
}

async function handleLeave() {
  const message = teamStore.isLeader
    ? 'Quitter cette équipe ? Si d\'autres membres restent, le rôle de chef sera transféré au membre le plus ancien ; sinon l\'équipe sera supprimée.'
    : 'Es-tu sûr de vouloir quitter cette équipe ?';
  if (!window.confirm(message)) {
    return;
  }
  await teamStore.leaveTeam();
}

async function handleDisband() {
  if (!window.confirm('Dissoudre définitivement cette équipe ? Tous les membres seront retirés et les invitations annulées.')) {
    return;
  }
  await teamStore.disbandTeam();
}
</script>

<style src="../../styles/common/teamModal.css" scoped></style>
