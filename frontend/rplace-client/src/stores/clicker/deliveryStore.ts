import { defineStore } from 'pinia';
import { ref } from 'vue';
import { useGameStore } from './game';
import { useUpgradeStore } from './upgradeStore';
import { useStructuresStore } from '../rplace/structures';

export interface Delivery {
    id: number;
    weight: number;
    value: number;
    startTime: number;
}

export const useDeliveryStore = defineStore('delivery', () => {
    const gameStore = useGameStore();
    const upgradeStore = useUpgradeStore();
    
    const activeDeliveries = ref<Delivery[]>([]);
    const timeoutIds = new Map<number, number>();

    /* Aider par l'IA pour structurer et faire fonctionner correctement */
    function startDelivery(weight: number) {
        if (weight <= 0) return;

        const baseValue = upgradeStore.config?.global.baseCarValue || 10;
        const dynamicBonus = upgradeStore.consumeAndGetTotalBonus();
        const entrepotBonus = 1 + 0.1 * useStructuresStore().ownedEntrepotCount;
        const totalValue = Math.round(weight * (baseValue + dynamicBonus) * entrepotBonus);
        const id = Date.now() + Math.random();

        const newDelivery: Delivery = {
            id,
            weight,
            value: totalValue,
            startTime: Date.now()
        };

        activeDeliveries.value.push(newDelivery);
        console.log(`[Clicker] Drone lance poids: ${newDelivery.weight}`);

        const timerId = window.setTimeout(() => {
            completeDelivery(id);
        }, 10000);
        timeoutIds.set(id, timerId);
    }

    /* Aider par l'IA pour structurer et faire fonctionner correctement */
    function completeDelivery(id: number) {
        const timerId = timeoutIds.get(id);
        if (timerId !== undefined) {
            window.clearTimeout(timerId);
            timeoutIds.delete(id);
        }

        const index = activeDeliveries.value.findIndex(d => d.id === id);
        if (index !== -1) {
            const delivery = activeDeliveries.value[index];
            if (!delivery) return;

            gameStore.money += delivery.value;
            gameStore.pendingSync += delivery.value;
            gameStore.syncToBackend();

            activeDeliveries.value.splice(index, 1);
            console.log(`[Clicker] Chemin fini: ✨ ${delivery.value} crédités`);
        }
    }

    function addParcelToDelivery(deliveryId: number, bonus: number) {
        const delivery = activeDeliveries.value.find(d => d.id === deliveryId);
        if (delivery) {
            delivery.value += (delivery.weight * bonus);
            console.log(`[Clicker] Colis ramassé ! Nouvelle valeur de la livraison: ${delivery.value} (Poids: ${delivery.weight}, Bonus: ${bonus})`);
        }
    }

    function reset() {
        timeoutIds.forEach(timerId => window.clearTimeout(timerId));
        timeoutIds.clear();
        activeDeliveries.value = [];
    }

    return {
        activeDeliveries,
        startDelivery,
        completeDelivery,
        addParcelToDelivery,
        reset
    };
});
