<template>
  <div class="chat-widget">
    <button
      v-if="!chatStore.isOpen"
      type="button"
      class="chat-toggle"
      @click="chatStore.setOpen(true)"
      aria-label="Ouvrir le chat global"
    >
      <span class="chat-toggle__icon" aria-hidden="true">💬</span>
      <span class="chat-toggle__label">CHAT</span>
      <span v-if="chatStore.unreadCount > 0" class="chat-toggle__badge">
        {{ chatStore.unreadCount > 99 ? '99+' : chatStore.unreadCount }}
      </span>
    </button>

    <section v-else class="chat-panel" aria-label="Chat global en temps réel">
      <header class="chat-panel__header">
        <div class="chat-panel__title-group">
          <span class="chat-panel__status" :class="{ 'is-online': chatStore.isSubscribed }" />
          <h3 class="chat-panel__title">CHAT GLOBAL</h3>
        </div>
        <button
          type="button"
          class="chat-panel__close"
          @click="chatStore.setOpen(false)"
          title="Réduire le chat"
          aria-label="Réduire le chat"
        >
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round">
            <line x1="18" y1="6" x2="6" y2="18"></line>
            <line x1="6" y1="6" x2="18" y2="18"></line>
          </svg>
        </button>
      </header>

      <div ref="messagesContainer" class="chat-panel__messages">
        <div v-if="chatStore.messages.length === 0" class="chat-panel__empty">
          Aucun message dans cette session.
        </div>

        <div
          v-for="entry in chatStore.messages"
          :key="entry.id"
          class="chat-entry"
          :class="{ 'chat-entry--error': entry.type === 'error' }"
        >
          <template v-if="entry.type === 'message'">
            <span class="chat-entry__time">{{ formatTime(entry.timestamp) }}</span>
            <span
              class="chat-entry__user"
              :class="{ 'chat-entry__user--me': entry.username === currentUsername }"
            >
              {{ entry.username }}
            </span>
            <span class="chat-entry__text">{{ entry.content }}</span>
          </template>
          <template v-else>
            <span class="chat-entry__error-text">{{ entry.content }}</span>
          </template>
        </div>
      </div>

      <form class="chat-panel__form" @submit.prevent="handleSubmit">
        <div class="chat-panel__input-row">
          <input
            v-model="draft"
            type="text"
            class="chat-panel__input"
            placeholder="Écrire un message..."
            autocomplete="off"
            @keydown.stop
            @keyup.stop
          />
          <button type="submit" class="chat-panel__send" :disabled="!canSend" title="Envoyer">
            Envoyer
          </button>
        </div>
        <div class="chat-panel__footer">
          <span class="chat-panel__hint">1 msg / sec</span>
          <span
            class="chat-panel__counter"
            :class="{ 'is-over': draftLength > MAX_CHAT_MESSAGE_LENGTH }"
          >
            {{ draftLength }} / {{ MAX_CHAT_MESSAGE_LENGTH }}
          </span>
        </div>
      </form>
    </section>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue';
import { useAuthStore } from '../../stores/auth';
import { MAX_CHAT_MESSAGE_LENGTH, useChatStore } from '../../stores/chat';

const authStore = useAuthStore();
const chatStore = useChatStore();

const draft = ref('');
const messagesContainer = ref<HTMLElement | null>(null);

const currentUsername = computed(() => authStore.user?.username ?? '');
const draftLength = computed(() => draft.value.trim().length);
const canSend = computed(() => draftLength.value > 0 && draftLength.value <= MAX_CHAT_MESSAGE_LENGTH);

function formatTime(isoTimestamp: string): string {
  const date = new Date(isoTimestamp);
  if (Number.isNaN(date.getTime())) {
    return '--:--';
  }
  return date.toLocaleTimeString('fr-FR', {
    hour: '2-digit',
    minute: '2-digit'
  });
}

function scrollToBottom() {
  nextTick(() => {
    if (messagesContainer.value) {
      messagesContainer.value.scrollTop = messagesContainer.value.scrollHeight;
    }
  });
}

function handleSubmit() {
  if (!canSend.value) {
    return;
  }
  const sent = chatStore.sendMessage(draft.value);
  if (sent) {
    draft.value = '';
  }
}

watch(
  () => chatStore.messages.length,
  () => {
    if (chatStore.isOpen) {
      scrollToBottom();
    }
  }
);

watch(
  () => chatStore.isOpen,
  (opened) => {
    if (opened) {
      scrollToBottom();
    }
  }
);
</script>

<style src="../../styles/rplace/chat.css" scoped></style>
