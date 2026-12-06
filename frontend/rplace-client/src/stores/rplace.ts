/* Aider par l'IA pour structurer et faire fonctionner correctement (j'en ai fait beaucoup moi meme, mais des partie debug par IA un peux partout)*/
import { defineStore } from 'pinia';
import { Client } from '@stomp/stompjs';
import axios from 'axios';
import { useAppStore } from './app';
import { useAuthStore } from './auth';
import { useGameStore } from './clicker/game';
import { useServerStore } from './common/serverStore';
import { useScoreboardStore } from './rplace/scoreboard';
import { useStatsStore } from './stats';
import { useStructuresStore } from './rplace/structures';
import { useChatStore } from './chat';
import { API_URL, WS_URL } from '../config/env';
import { getEffectivePixelPrice, type BiomeType } from '../scripts/rplace/biomes';
 
let soldeTimer: any = null;
let cooldownTimer: ReturnType<typeof setInterval> | null = null;
let configPromise: Promise<void> | null = null;
let isIntentionalDisconnect = false;

export interface PixelData {
  x: number;
  y: number;
  color: string;
  price: number;
  ownerName?: string;
  lastModifiedAt?: string;
  biome?: BiomeType;
  isCapital?: boolean;
  free?: boolean;
}

export const useRPlaceStore = defineStore('rplace', {
  state: () => ({
    pixels: [] as PixelData[],
    ownedColors: [] as string[],
    gridSize: 0,
    selectedColor: '#FF4500',
    cooldownSeconds: 0,
    cooldownMs: 0,
    stompClient: null as Client | null,
    isInitialLoaded: false,
    initialPrice: 10,
    hoveredPixel: { x: -1, y: -1 },
    showBuyModal: false,
    colorToBuy: '',
    isBuying: false,
    errorMessage: '',
    soldePannelMessage: ''
  }),
  getters: {
    hoveredPixelData: (state) => {
      if (state.hoveredPixel.x === -1 || state.gridSize === 0) return null;
      const index = state.hoveredPixel.y * state.gridSize + state.hoveredPixel.x;
      return state.pixels[index] || null;
    },
    hasCapital: (state) => {
      const authStore = useAuthStore();
      const username = authStore.user?.username;
      if (!username) return false;
      return state.pixels.some((p) => p.isCapital === true && p.ownerName === username);
    }
  },
  actions: {
    async fetchConfig() {
      if (this.gridSize > 0) return;
      if (configPromise) return configPromise;

      configPromise = (async () => {
        try {
          const response = await axios.get(`${API_URL}/api/config/rplace`);
          this.gridSize = response.data.gridSize;
          this.pixels = Array.from({ length: this.gridSize * this.gridSize }, (_, i) => ({
            x: i % this.gridSize,
            y: Math.floor(i / this.gridSize),
            color: '#FFFFFF',
            price: this.initialPrice,
            biome: 'PLAINE',
            isCapital: false
          }));
          console.log(`Configuration récupérée : Grille de ${this.gridSize}x${this.gridSize}`);
        } catch (error) {
          console.error('Impossible de récupérer la config r/place', error);
          this.gridSize = 100;
          this.pixels = Array.from({ length: 100 * 100 }, (_, i) => ({
            x: i % 100,
            y: Math.floor(i / 100),
            color: '#FFFFFF',
            price: 10,
            biome: 'PLAINE',
            isCapital: false
          }));
        }
      })().finally(() => {
        configPromise = null;
      });

      return configPromise;
    },

    async fetchInitialBoard() {
      if (this.isInitialLoaded) return;
      if (this.gridSize === 0) await this.fetchConfig();

      try {
        const structuresStore = useStructuresStore();
        const [response] = await Promise.all([
          axios.get(`${API_URL}/api/pixels`),
          structuresStore.fetchStructures()
        ]);
        if (Array.isArray(response.data)) {
          response.data.forEach((pixel: any) => {
            const index = pixel.y * this.gridSize + pixel.x;
            if (index < this.pixels.length) {
              this.pixels[index] = {
                x: pixel.x,
                y: pixel.y,
                color: pixel.color,
                price: pixel.price > 0 ? pixel.price : this.initialPrice,
                ownerName: pixel.ownerName,
                lastModifiedAt: pixel.lastModifiedAt,
                biome: pixel.biome || 'PLAINE',
                isCapital: Boolean(pixel.isCapital)
              };
            }
          });
          this.isInitialLoaded = true;
        }
      } catch (error) {
        console.error('Initialisation de la map échouée', error);
      }
    },

    connectWebSocket() {
      const authStore = useAuthStore();
      if (this.stompClient || !authStore.token) return;

      isIntentionalDisconnect = false;
      let hasConnected = false;

      const connectHeaders: Record<string, string> = {
        Authorization: `Bearer ${authStore.token}`
      };

      const serverStore = useServerStore();

      this.stompClient = new Client({
        brokerURL: WS_URL,
        connectHeaders: connectHeaders,
        onConnect: () => {
          hasConnected = true;
          serverStore.reportSuccess();
          if (!this.isInitialLoaded) {
            void this.fetchInitialBoard();
          }
          this.stompClient?.subscribe('/topic/board', (message) => {
            const pixelData = JSON.parse(message.body);
            this.updatePixelFromWS(pixelData);
          });

          const scoreboardStore = useScoreboardStore();
          this.stompClient?.subscribe('/topic/scoreboard', (message) => {
            const update = JSON.parse(message.body);
            if (update.type === 'full') {
              scoreboardStore.entries = update.entries;
              scoreboardStore.lastUpdated = new Date();
            }
            if (update.type === 'record') {
              const entry = scoreboardStore.entries.find(e => e.username === update.username);
              if (entry) {
                entry.pixelRecord = update.pixelRecord;
                scoreboardStore.lastUpdated = new Date();
              }
            }
          });

          if (authStore.user?.username) {
            this.stompClient?.subscribe(`/topic/errors/${authStore.user.username}`, (message) => {
              try {
                const payload = JSON.parse(message.body);
                const msg = payload?.message || 'Action refusée';
                this.errorMessage = msg;
                this.triggerSoldePannel(msg);
              } catch {
                this.errorMessage = message.body;
                this.triggerSoldePannel(message.body);
              }
            });
          }

          const statsStore = useStatsStore();
          statsStore.subscribeToMyStats();

          const structuresStore = useStructuresStore();
          this.stompClient?.subscribe('/topic/structures', (message) => {
            try {
              const event = JSON.parse(message.body);
              structuresStore.handleStructureEvent(event);
            } catch (e) {
              console.error('[Structures] Erreur parsing event WS', e);
            }
          });

          const chatStore = useChatStore();
          chatStore.subscribeToChat();
        },
        onStompError: (frame) => {
          console.error('[ServerSecurity] Erreur STOMP', frame);
          if (!hasConnected) {
            this.disconnectWebSocket();
            if (authStore.isAuthenticated) {
              authStore.logout();
              useAppStore().showAuth = true;
            }
          }
        },
        onWebSocketClose: () => {
          useChatStore().unsubscribeFromChat();
          if (!isIntentionalDisconnect && serverStore.isOnline) {
            console.warn('[ServerSecurity] WebSocket fermé');
            serverStore.reportFailure();
          }
        }
      });

      this.stompClient.activate();
    },

    disconnectWebSocket() {
      isIntentionalDisconnect = true;
      useChatStore().resetSession();
      if (this.stompClient) {
        this.stompClient.deactivate();
        this.stompClient = null;
      }
    },

    reset() {
      if (cooldownTimer) {
        clearInterval(cooldownTimer);
        cooldownTimer = null;
      }
      if (soldeTimer) {
        clearTimeout(soldeTimer);
        soldeTimer = null;
      }
      this.cooldownMs = 0;
      this.cooldownSeconds = 0;
      this.isInitialLoaded = false;
      this.ownedColors = [];
      this.errorMessage = '';
      this.soldePannelMessage = '';
    },

    updatePixelFromWS(data: PixelData | PixelData[]) {
      const authStore = useAuthStore();
      const gameStore = useGameStore();
      const structuresStore = useStructuresStore();

      const processSinglePixel = (pixelData: PixelData) => {
        const index = pixelData.y * this.gridSize + pixelData.x;

        if (pixelData.ownerName === authStore.user?.username && !pixelData.free) {
          const oldPixel = this.pixels[index];
          const pricePaid = oldPixel
            ? getEffectivePixelPrice(oldPixel, this.initialPrice, structuresStore.structures, authStore.user?.username)
            : this.initialPrice;
          gameStore.money -= pricePaid;
        }

        this.pixels[index] = pixelData;
      };

      if (Array.isArray(data)) {
        data.forEach(processSinglePixel);
      } else {
        processSinglePixel(data);
      }
    },

    placePixel(x: number, y: number) {
      const authStore = useAuthStore();
      const gameStore = useGameStore();
      const structuresStore = useStructuresStore();
      const index = y * this.gridSize + x;
      const pixel = this.pixels[index];

      if (this.cooldownMs > 0) {
        throw new Error(`Cooldown actif: encore ${this.cooldownSeconds}s`);
      }

      const effectivePrice = getEffectivePixelPrice(
        pixel,
        this.initialPrice,
        structuresStore.structures,
        authStore.user?.username
      );
      if (pixel && gameStore.money < effectivePrice) {
        this.triggerSoldePannel("Solde insuffisant !");
        throw new Error("Solde insuffisant !");
      }

      if (!this.stompClient || !this.stompClient.connected) {
        throw new Error("WebSocket non connecté");
      }

      const payload = { x, y, color: this.selectedColor };
      this.stompClient.publish({
        destination: '/app/place',
        body: JSON.stringify(payload)
      });

      this.startCooldown();
    },

    startCooldown(durationMs?: number) {
      if (cooldownTimer) {
        clearInterval(cooldownTimer);
        cooldownTimer = null;
      }

      const structuresStore = useStructuresStore();
      const targetDurationMs = Math.max(0, durationMs ?? structuresStore.effectiveCooldownMs);
      if (targetDurationMs === 0) {
        this.cooldownMs = 0;
        this.cooldownSeconds = 0;
        return;
      }

      const endsAt = Date.now() + targetDurationMs;
      this.cooldownMs = targetDurationMs;
      this.cooldownSeconds = Math.ceil(targetDurationMs / 100) / 10;

      cooldownTimer = setInterval(() => {
        const remaining = Math.max(0, endsAt - Date.now());
        this.cooldownMs = remaining;
        this.cooldownSeconds = remaining > 0 ? Math.ceil(remaining / 100) / 10 : 0;
        if (remaining <= 0 && cooldownTimer) {
          clearInterval(cooldownTimer);
          cooldownTimer = null;
        }
      }, 50);
    },

    async fetchOwnedColors() {
      const authStore = useAuthStore();
      if (!authStore.isAuthenticated) return;
      try {
        const response = await axios.get(`${API_URL}/api/user/rplace/colors/owned`, {
          headers: { Authorization: `Bearer ${authStore.token}` }
        });
        this.ownedColors = response.data;
      } catch (error) {
        console.error('Erreur lors de la récupération des couleurs possédées', error);
      }
    },

    async buyColor(color: string) {
      const authStore = useAuthStore();
      const gameStore = useGameStore();
      try {
        await axios.post(`${API_URL}/api/user/rplace/colors/buy`,
          { color },
          { headers: { Authorization: `Bearer ${authStore.token}` } }
        );
        this.ownedColors.push(color);
        gameStore.money -= 500;
        return true;
      } catch (error: any) {
        throw new Error(error.response?.data?.message || "Erreur lors de l'achat");
      }
    },

    openBuyModal(color: string) {
      this.colorToBuy = color.toUpperCase();
      this.errorMessage = '';
      this.showBuyModal = true;
    },

    async confirmColorPurchase() {
      if (!this.colorToBuy) return;
      this.isBuying = true;
      this.errorMessage = '';
      try {
        await this.buyColor(this.colorToBuy);
        this.selectedColor = this.colorToBuy;
        this.showBuyModal = false;
      } catch (err: any) {
        this.errorMessage = err.message;
      } finally {
        this.isBuying = false;
      }
    },

    triggerSoldePannel(message: string) {
      if (soldeTimer) clearTimeout(soldeTimer);
      
      this.soldePannelMessage = message;
 
      soldeTimer = setTimeout(() => {
        this.soldePannelMessage = '';
        soldeTimer = null;
      }, 3000);
    }
  }
});

