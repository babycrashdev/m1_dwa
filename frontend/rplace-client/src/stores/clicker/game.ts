/* Aider par l'IA pour structurer et faire fonctionner correctement */
import { defineStore } from 'pinia';
import { ref } from 'vue';
import axios from 'axios';
import { useUpgradeStore } from './upgradeStore';
import { useDeliveryStore } from './deliveryStore';
import { API_URL } from '../../config/env';

export const useGameStore = defineStore('game', () => {
    const money = ref(0);
    const pendingSync = ref(0);
    const pendingClicks = ref(0);
    const pendingParcels = ref(0);
    const currentWeight = ref(0);
    const spawnProgress = ref(0);
    
    const SPAWN_INTERVAL_MS = 4000;
    const TICK_INTERVAL_MS = 50;
    
    const upgradeStore = useUpgradeStore();
    const deliveryStore = useDeliveryStore();

    function addWeight(amount: number = 1) {
        currentWeight.value += amount;
        pendingClicks.value += 1;
    }

    let isSyncing = false;

    async function syncToBackend() {
        if (isSyncing) return;
        if (pendingSync.value === 0 && pendingClicks.value === 0 && pendingParcels.value === 0) return;

        const token = localStorage.getItem('token');
        if (!token) return;

        const amountToSync = pendingSync.value;
        const clicksToSync = pendingClicks.value;
        const parcelsToSync = pendingParcels.value;

        isSyncing = true;
        try {
            await axios.post(`${API_URL}/api/user/clicker/sync`,
                { 
                    amount: amountToSync,
                    clicks: clicksToSync,
                    parcels: parcelsToSync
                },
                { headers: { Authorization: `Bearer ${token}` } }
            );

            pendingSync.value -= amountToSync;
            pendingClicks.value -= clicksToSync;
            pendingParcels.value -= parcelsToSync;
            
            console.log(`[Game] Sync réussie: ✨${amountToSync}, 👆${clicksToSync}, 📦${parcelsToSync}`);
        } catch (error) {
            console.error("[Game] Échec de la synchronisation:", error);
        } finally {
            isSyncing = false;
        }
    }

    function spawnGroupedCar() {
        if (currentWeight.value > 0) {
            pendingParcels.value += currentWeight.value;
            deliveryStore.startDelivery(currentWeight.value);
            currentWeight.value = 0;
        }
    }

    let progressInterval: number | null = null;
    function startSpawnerTimer() {
        if (progressInterval) return;
        
        console.log("[Game] Démarrage du timer (4s)");
        progressInterval = window.setInterval(() => {
            spawnProgress.value += (TICK_INTERVAL_MS / SPAWN_INTERVAL_MS) * 100;

            if (spawnProgress.value >= 100) {
                spawnProgress.value = 0;
                spawnGroupedCar();
            }
        }, TICK_INTERVAL_MS);
    }

    function stopSpawnerTimer() {
        if (progressInterval) {
            window.clearInterval(progressInterval);
            progressInterval = null;
        }
    }

    function reset() {
        stopSpawnerTimer();
        money.value = 0;
        pendingSync.value = 0;
        pendingClicks.value = 0;
        pendingParcels.value = 0;
        currentWeight.value = 0;
        spawnProgress.value = 0;
        isSyncing = false;
    }

    return {
        money,
        currentWeight,
        spawnProgress,
        pendingSync,
        addWeight,
        startSpawnerTimer,
        stopSpawnerTimer,
        syncToBackend,
        reset
    };
});
