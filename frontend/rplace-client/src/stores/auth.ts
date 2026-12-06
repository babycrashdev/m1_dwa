import { defineStore } from 'pinia';
import { ref, computed } from 'vue';
import { useDeliveryStore } from './clicker/deliveryStore';
import { useGameStore } from './clicker/game';
import { useUpgradeStore } from './clicker/upgradeStore';
import { useRPlaceStore } from './rplace';
import { useStructuresStore } from './rplace/structures';
import { useTeamStore } from './team';

function parseStoredUser() {
    const raw = localStorage.getItem('user');
    if (!raw) return null;
    try {
        return JSON.parse(raw);
    } catch {
        localStorage.removeItem('user');
        return null;
    }
}

export const useAuthStore = defineStore('auth', () => {
    const token = ref<string | null>(localStorage.getItem('token') || null);
    const user = ref<any>(parseStoredUser());
    
    const isAuthenticated = computed(() => !!token.value);

    function setToken(newToken: string) {
        token.value = newToken;
        localStorage.setItem('token', newToken);
    }

    function setUser(newUser: any) {
        user.value = newUser;
        localStorage.setItem('user', JSON.stringify(newUser));
    }

    function logout() {
        token.value = null;
        user.value = null;
        localStorage.removeItem('token');
        localStorage.removeItem('user');

        useDeliveryStore().reset();
        useGameStore().reset();
        useUpgradeStore().reset();
        useStructuresStore().reset();
        useRPlaceStore().reset();
        useTeamStore().reset();
        useRPlaceStore().disconnectWebSocket();
    }

    return {
        token,
        user,
        isAuthenticated,
        setToken,
        setUser,
        logout
    };
});
