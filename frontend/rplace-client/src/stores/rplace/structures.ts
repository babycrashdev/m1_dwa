import { defineStore } from 'pinia';
import { ref, computed } from 'vue';
import axios from 'axios';
import { API_URL } from '../../config/env';
import { useRPlaceStore } from '../rplace';
import { useAuthStore } from '../auth';
import { useMapStore } from '../clicker/mapStore';

export interface StructureDTO {
  id: number;
  ownerName: string;
  buildingType: string;
  x: number;
  y: number;
  size: number;
  hp: number;
  maxHp: number;
  slotId: number | null;
}

export interface DeployModeState {
  active: boolean;
  slotIndex: number;
  buildingType: string;
  size: number;
}

export interface StructureWsEvent {
  action: 'CREATED' | 'UPDATED' | 'DESTROYED';
  structure?: StructureDTO;
  structureId?: number;
  slotId?: number;
}

export const useStructuresStore = defineStore('structures', () => {
  const structures = ref<StructureDTO[]>([]);
  const deployMode = ref<DeployModeState | null>(null);
  const isDeploying = ref(false);

  async function fetchStructures() {
    try {
      const response = await axios.get<StructureDTO[]>(`${API_URL}/api/rplace/structures`);
      if (Array.isArray(response.data)) {
        structures.value = response.data;
      }
    } catch (error) {
      console.error('[Structures] Erreur chargement des structures:', error);
    }
  }

  function handleStructureEvent(event: StructureWsEvent) {
    if (!event) return;
    const existing = event.structureId !== undefined
      ? structures.value.find((s) => s.id === event.structureId)
      : undefined;

    if ((event.action === 'CREATED' || event.action === 'UPDATED') && event.structure) {
      const incoming = event.structure;
      const idx = structures.value.findIndex((s) => s.id === incoming.id);
      if (idx !== -1) {
        structures.value[idx] = incoming;
      } else {
        structures.value.push(incoming);
      }
    } else if (event.action === 'DESTROYED' && event.structureId !== undefined) {
      structures.value = structures.value.filter((s) => s.id !== event.structureId);
    }

    if (event.action === 'CREATED' || event.action === 'DESTROYED') {
      const authStore = useAuthStore();
      const currentUsername = authStore.user?.username;
      const eventOwner = event.action === 'CREATED' ? event.structure?.ownerName : existing?.ownerName;
      if (authStore.isAuthenticated && currentUsername && eventOwner === currentUsername) {
        useMapStore().fetchMapState();
      }
    }
  }

  function startDeployMode(slotIndex: number, buildingType: string, size: number) {
    deployMode.value = {
      active: true,
      slotIndex,
      buildingType: buildingType.toUpperCase(),
      size: size > 0 ? size : 3,
    };
  }

  function cancelDeployMode() {
    deployMode.value = null;
  }

  function canDeployAt(x: number, y: number, size: number): { valid: boolean; reason?: string } {
    const rplaceStore = useRPlaceStore();
    const authStore = useAuthStore();
    const username = authStore.user?.username;
    const gridSize = rplaceStore.gridSize;

    if (!username || gridSize <= 0) {
      return { valid: false, reason: 'Grille non prête' };
    }
    if (x < 0 || y < 0 || x + size > gridSize || y + size > gridSize) {
      return { valid: false, reason: 'Zone hors limites' };
    }

    for (let dy = 0; dy < size; dy++) {
      for (let dx = 0; dx < size; dx++) {
        const px = x + dx;
        const py = y + dy;
        const pixel = rplaceStore.pixels[py * gridSize + px];
        if (!pixel || pixel.ownerName !== username) {
          return { valid: false, reason: `Toutes les cases ${size}×${size} doivent vous appartenir` };
        }
        if (pixel.isCapital) {
          return { valid: false, reason: 'Impossible de déployer sur une Capitale' };
        }
      }
    }

    const overlaps = structures.value.some(
      (s) => s.x < x + size && s.x + s.size > x && s.y < y + size && s.y + s.size > y
    );
    if (overlaps) {
      return { valid: false, reason: 'Zone occupée par un bâtiment existant' };
    }

    return { valid: true };
  }

  async function confirmDeploy(x: number, y: number) {
    const mode = deployMode.value;
    if (!mode || isDeploying.value) return;

    const rplaceStore = useRPlaceStore();
    const check = canDeployAt(x, y, mode.size);
    if (!check.valid) {
      rplaceStore.triggerSoldePannel(check.reason || 'Zone de déploiement invalide');
      return;
    }

    isDeploying.value = true;
    try {
      const response = await axios.post<StructureDTO>(`${API_URL}/api/rplace/structures/deploy`, {
        slotIndex: mode.slotIndex,
        x,
        y,
      });
      if (response.data) {
        handleStructureEvent({ action: 'CREATED', structure: response.data });
      }
      deployMode.value = null;
      rplaceStore.triggerSoldePannel(`Bâtiment ${mode.buildingType} déployé !`);
    } catch (error: any) {
      const msg = error.response?.data?.message || error.response?.data || 'Déploiement impossible';
      rplaceStore.triggerSoldePannel(msg);
    } finally {
      isDeploying.value = false;
    }
  }

  function getStructureBySlotId(slotId?: number | null): StructureDTO | undefined {
    if (!slotId) return undefined;
    return structures.value.find((s) => s.slotId === slotId);
  }

  function getStructureAtPixel(x: number, y: number): StructureDTO | undefined {
    return structures.value.find(
      (s) => x >= s.x && x < s.x + s.size && y >= s.y && y < s.y + s.size
    );
  }

  const ownedEntrepotCount = computed(() => {
    const username = useAuthStore().user?.username;
    if (!username) return 0;
    return structures.value.filter(
      (s) => s.ownerName === username && s.buildingType === 'ENTREPOT'
    ).length;
  });

  const ownedCarrossierCount = computed(() => {
    const username = useAuthStore().user?.username;
    if (!username) return 0;
    return structures.value.filter(
      (s) => s.ownerName === username && s.buildingType === 'CARROSSIER'
    ).length;
  });

  const effectiveCooldownMs = computed(() =>
    Math.max(400, 1000 - ownedCarrossierCount.value * 200)
  );

  function reset() {
    structures.value = [];
    deployMode.value = null;
    isDeploying.value = false;
  }

  return {
    structures,
    deployMode,
    isDeploying,
    ownedEntrepotCount,
    ownedCarrossierCount,
    effectiveCooldownMs,
    fetchStructures,
    handleStructureEvent,
    startDeployMode,
    cancelDeployMode,
    canDeployAt,
    confirmDeploy,
    getStructureBySlotId,
    getStructureAtPixel,
    reset,
  };
});
