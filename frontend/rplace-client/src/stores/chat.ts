import { defineStore } from 'pinia';
import { ref } from 'vue';
import type { StompSubscription } from '@stomp/stompjs';
import { useAuthStore } from './auth';
import { useRPlaceStore } from './rplace';

export const MAX_CHAT_MESSAGE_LENGTH = 200;
const MAX_SESSION_MESSAGES = 200;

export interface ChatEntry {
  id: number;
  type: 'message' | 'error';
  username?: string;
  content: string;
  timestamp: string;
}

export const useChatStore = defineStore('chat', () => {
  const authStore = useAuthStore();
  const rplaceStore = useRPlaceStore();

  const messages = ref<ChatEntry[]>([]);
  const isOpen = ref(false);
  const unreadCount = ref(0);
  const isSubscribed = ref(false);

  let nextId = 1;
  let chatSubscription: StompSubscription | null = null;
  let errorSubscription: StompSubscription | null = null;

  function pushEntry(entry: Omit<ChatEntry, 'id'>) {
    messages.value.push({
      id: nextId++,
      ...entry
    });
    if (messages.value.length > MAX_SESSION_MESSAGES) {
      messages.value.splice(0, messages.value.length - MAX_SESSION_MESSAGES);
    }
  }

  function unsubscribeFromChat() {
    try {
      chatSubscription?.unsubscribe();
    } catch {
      // Ignore cleanup errors when socket is already closing
    }
    try {
      errorSubscription?.unsubscribe();
    } catch {
      // Ignore cleanup errors when socket is already closing
    }
    chatSubscription = null;
    errorSubscription = null;
    isSubscribed.value = false;
  }

  function subscribeToChat() {
    if (!authStore.isAuthenticated || !rplaceStore.stompClient || !rplaceStore.stompClient.connected) {
      return;
    }

    unsubscribeFromChat();

    chatSubscription = rplaceStore.stompClient.subscribe('/topic/chat', (frame) => {
      try {
        const data = JSON.parse(frame.body) as {
          username: string;
          content: string;
          timestamp: string;
        };
        pushEntry({
          type: 'message',
          username: data.username,
          content: data.content,
          timestamp: data.timestamp || new Date().toISOString()
        });
        if (!isOpen.value) {
          unreadCount.value++;
        }
      } catch (err) {
        console.error('[ChatStore] Impossible de parser le message reçu', err);
      }
    });

    errorSubscription = rplaceStore.stompClient.subscribe('/user/queue/chat-errors', (frame) => {
      try {
        const data = JSON.parse(frame.body) as {
          code?: string;
          message: string;
          timestamp?: string;
        };
        pushEntry({
          type: 'error',
          content: data.message,
          timestamp: data.timestamp || new Date().toISOString()
        });
      } catch (err) {
        console.error('[ChatStore] Impossible de parser le retour d\'erreur', err);
      }
    });

    isSubscribed.value = true;
  }

  function sendMessage(content: string): boolean {
    if (!authStore.isAuthenticated) {
      return false;
    }

    const trimmed = content.trim();
    if (trimmed.length === 0 || trimmed.length > MAX_CHAT_MESSAGE_LENGTH) {
      return false;
    }

    if (!rplaceStore.stompClient || !rplaceStore.stompClient.connected) {
      pushEntry({
        type: 'error',
        content: 'Connexion au chat indisponible.',
        timestamp: new Date().toISOString()
      });
      return false;
    }

    rplaceStore.stompClient.publish({
      destination: '/app/chat',
      body: JSON.stringify({ content })
    });
    return true;
  }

  function setOpen(open: boolean) {
    isOpen.value = open;
    if (open) {
      unreadCount.value = 0;
    }
  }

  function toggleOpen() {
    setOpen(!isOpen.value);
  }

  function resetSession() {
    unsubscribeFromChat();
    messages.value = [];
    unreadCount.value = 0;
    isOpen.value = false;
  }

  return {
    messages,
    isOpen,
    unreadCount,
    isSubscribed,
    subscribeToChat,
    unsubscribeFromChat,
    sendMessage,
    setOpen,
    toggleOpen,
    resetSession
  };
});
