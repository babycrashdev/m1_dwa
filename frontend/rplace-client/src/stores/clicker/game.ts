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
    let lastSyncAt = 0;
    let syncRetryTimer: number | null = null;

    async function syncToBackend() {
        if (isSyncing) return;
        if (pendingSync.value === 0 && pendingClicks.value === 0 && pendingParcels.value === 0) return;

        const token = localStorage.getItem('token');
        if (!token) return;

        const elapsedSinceLastSync = Date.now() - lastSyncAt;
        if (elapsedSinceLastSync < 1500) {
            if (syncRetryTimer === null) {
                syncRetryTimer = window.setTimeout(() => {
                    syncRetryTimer = null;
                    syncToBackend();
                }, 1500 - elapsedSinceLastSync);
            }
            return;
        }

        if (syncRetryTimer !== null) {
            window.clearTimeout(syncRetryTimer);
            syncRetryTimer = null;
        }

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

            lastSyncAt = Date.now();
            pendingSync.value = Math.max(0, pendingSync.value - amountToSync);
            pendingClicks.value = Math.max(0, pendingClicks.value - clicksToSync);
            pendingParcels.value = Math.max(0, pendingParcels.value - parcelsToSync);
        } catch (error: any) {
            console.error("[Game] Échec de la synchronisation:", error);
            if (error?.response?.status === 400) {
                pendingSync.value = Math.max(0, pendingSync.value - amountToSync);
                pendingClicks.value = Math.max(0, pendingClicks.value - clicksToSync);
                pendingParcels.value = Math.max(0, pendingParcels.value - parcelsToSync);
                upgradeStore.fetchState();
            }
        } finally {
            isSyncing = false;
            if (
                (pendingSync.value > 0 || pendingClicks.value > 0 || pendingParcels.value > 0) &&
                syncRetryTimer === null
            ) {
                const waitMs = Math.max(0, 1500 - (Date.now() - lastSyncAt));
                syncRetryTimer = window.setTimeout(() => {
                    syncRetryTimer = null;
                    syncToBackend();
                }, waitMs);
            }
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
        if (syncRetryTimer !== null) {
            window.clearTimeout(syncRetryTimer);
            syncRetryTimer = null;
        }
        lastSyncAt = 0;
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
