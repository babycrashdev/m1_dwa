import { defineStore, storeToRefs } from 'pinia';
import { ref, computed } from 'vue';
import axios from 'axios';
import { useRPlaceStore } from '../rplace';
import { useAuthStore } from '../auth';
import { useGameStore } from '../clicker/game';
import { useStructuresStore } from './structures';
import { API_URL } from '../../config/env';
import { getEffectivePixelPrice } from '../../scripts/rplace/biomes';

export const useBrushPanelStore = defineStore('brushPanel', () => {
  const rplaceStore = useRPlaceStore();
  const authStore = useAuthStore();
  const gameStore = useGameStore();
  const structuresStore = useStructuresStore();

  const { pixels, gridSize, initialPrice, stompClient, cooldownSeconds, cooldownMs } = storeToRefs(rplaceStore);

  const isBrushActive = ref(false);
  const brushSize = ref(0);
  const brushShape = ref<'square' | 'circle'>('square');
  const ownedBrushes = ref<string[]>([]);

  const showBuyModal = ref(false);
  const brushToBuy = ref('');
  const isBuying = ref(false);
  const errorMessage = ref('');

  const prices: Record<string, number> = {
    "3x3": 500,
    "5x5": 1000,
    "7x7": 2500,
    "9x9": 5000,
    "C3x3": 750,
    "C5x5": 1500,
    "C7x7": 3500,
    "C9x9": 7500
  };

  const brushTotalPrice = computed(() => {
    if (!isBrushActive.value || rplaceStore.hoveredPixel.x === -1 || gridSize.value === 0) return 0;

    let total = 0;
    const offset = Math.floor(brushSize.value / 2);
    const cx = rplaceStore.hoveredPixel.x;
    const cy = Math.max(offset, Math.min(rplaceStore.hoveredPixel.y, gridSize.value - 1 - offset));

    const radiusSq = Math.pow((brushSize.value - 0.5) / 2, 2);

    for (let dy = -offset; dy <= offset; dy++) {
      for (let dx = -offset; dx <= offset; dx++) {
        if (brushShape.value === 'circle') {
          const distSq = dx * dx + dy * dy;
          if (distSq > radiusSq) continue;
        }

        const nx = ((cx + dx) % gridSize.value + gridSize.value) % gridSize.value;
        const ny = cy + dy;

        if (ny >= 0 && ny < gridSize.value) {
          const index = ny * gridSize.value + nx;
          total += getEffectivePixelPrice(
            pixels.value[index],
            initialPrice.value,
            structuresStore.structures,
            authStore.user?.username
          );
        }
      }
    }
    return total;
  });

  const isLocked = (size: number, shape: 'square' | 'circle') => {
    const key = shape === 'circle' ? `C${size}x${size}` : `${size}x${size}`;
    return !ownedBrushes.value.includes(key);
  };

  const handleBrushClick = (size: number) => {
    const sizeStr = brushShape.value === 'circle' ? `C${size}x${size}` : `${size}x${size}`;
    if (isLocked(size, brushShape.value)) {
      brushToBuy.value = sizeStr;
      showBuyModal.value = true;
      errorMessage.value = '';
    } else {
      brushSize.value = size;
    }
  };

  const handleShapeChange = (shape: 'square' | 'circle') => {
    brushShape.value = shape;
    if (brushSize.value > 0 && isLocked(brushSize.value, shape)) {
      brushSize.value = 0;
    }
  };

  const confirmPurchase = async () => {
    isBuying.value = true;
    errorMessage.value = '';
    try {
      await buyBrush(brushToBuy.value);
      showBuyModal.value = false;
      const cleanSize = brushToBuy.value.replace('C', '').split('x')[0];
      brushSize.value = parseInt(cleanSize || '0');
    } catch (err: any) {
      errorMessage.value = err.message;
    } finally {
      isBuying.value = false;
    }
  };

  async function fetchOwnedBrushes() {
    if (!authStore.isAuthenticated) return;
    try {
      const response = await axios.get(`${API_URL}/api/user/rplace/brushes/owned`, {
        headers: { Authorization: `Bearer ${authStore.token}` }
      });
      ownedBrushes.value = response.data;
    } catch (error) {
      console.error('Erreur lors de la récupération des pinceaux possédés', error);
    }
  }

  async function buyBrush(upgrade: string) {
    try {
      await axios.post(`${API_URL}/api/user/rplace/brushes/buy`,
        { upgrade },
        { headers: { Authorization: `Bearer ${authStore.token}` } }
      );
      ownedBrushes.value.push(upgrade);
      gameStore.money -= prices[upgrade] || 0;
      return true;
    } catch (error: any) {
      console.error(`[Brush] Échec de l'achat pour ${upgrade}`, error);
      throw new Error(error.response?.data?.message || "Erreur lors de l'achat");
    }
  }

  function placeBrushPixels(cx: number, cy: number) {
    if (!rplaceStore.hasCapital) {
      rplaceStore.triggerSoldePannel("Posez d'abord votre Capitale (1 pixel) !");
      throw new Error("Capitale requise avant d'utiliser un pinceau");
    }
    if (cooldownMs.value > 0) {
      throw new Error(`Cooldown actif: encore ${cooldownSeconds.value}s`);
    }

    if (!stompClient.value || !stompClient.value.connected) {
      throw new Error("WebSocket non connecté");
    }

    const totalCost = brushTotalPrice.value;
    if (gameStore.money < totalCost) {
      rplaceStore.triggerSoldePannel("Solde insuffisant !");
      throw new Error(`Solde insuffisant ! Besoin de ${totalCost} moneys.`);
    }

    // GENERE PAR L'IA EN BAS
    const pixelsToPlace = [];
    const offset = Math.floor(brushSize.value / 2);
    const radiusSq = Math.pow((brushSize.value - 0.5) / 2, 2);

    for (let dy = -offset; dy <= offset; dy++) {
      for (let dx = -offset; dx <= offset; dx++) {
        if (brushShape.value === 'circle') {
          const distSq = dx * dx + dy * dy;
          if (distSq > radiusSq) continue;
        }

        const nx = ((cx + dx) % gridSize.value + gridSize.value) % gridSize.value;
        const ny = cy + dy;
        if (ny >= 0 && ny < gridSize.value) {
          pixelsToPlace.push({ x: nx, y: ny, color: rplaceStore.selectedColor });
        }
      }
    }
    /* GENERE PAR L'IA EN HAUT */

    stompClient.value.publish({
      destination: '/app/place-brush',
      body: JSON.stringify(pixelsToPlace)
    });

    rplaceStore.startCooldown();
  }

  return {
    isBrushActive,
    brushSize,
    brushShape,
    ownedBrushes,
    showBuyModal,
    brushToBuy,
    isBuying,
    errorMessage,
    prices,
    brushTotalPrice,
    isLocked,
    handleBrushClick,
    handleShapeChange,
    confirmPurchase,
    fetchOwnedBrushes,
    buyBrush,
    placeBrushPixels
  };
});
