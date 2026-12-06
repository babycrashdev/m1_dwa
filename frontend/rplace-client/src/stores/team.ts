import { defineStore } from 'pinia';
import { ref, computed } from 'vue';
import axios from 'axios';
import { API_URL } from '../config/env';
import { useAuthStore } from './auth';
import { useGameStore } from './clicker/game';

export interface TeamMemberDTO {
    username: string;
    role: 'LEADER' | 'MEMBER';
    joinedAt: string | null;
}

export interface TeamSummaryDTO {
    id: number;
    name: string;
    leaderUsername: string;
    memberCount: number;
    maxMembers: number;
}

export interface TeamDetailDTO {
    id: number;
    name: string;
    leaderUsername: string;
    maxMembers: number;
    createdAt: string;
    members: TeamMemberDTO[];
}

export interface TeamInvitationDTO {
    id: number;
    teamId: number;
    teamName: string;
    invitedUsername: string;
    invitedByUsername: string;
    status: string;
    createdAt: string;
}

const REQUEST_TIMEOUT_MS = 8000;

function extractErrorMessage(err: unknown, fallback: string): string {
    if (axios.isAxiosError(err)) {
        if (err.code === 'ECONNABORTED') {
            return 'Le serveur met trop de temps à répondre (timeout). Vérifie que le backend tourne bien.';
        }
        if (err.response?.status === 404 && (err.config?.url || '').includes('/api/teams')) {
            const data = err.response.data as { error?: string; message?: string } | undefined;
            if (!data || !data.error) {
                return 'Route /api/teams introuvable (404) : redémarre le backend pour charger la nouvelle version.';
            }
        }
        const data = err.response?.data as { message?: string } | string | undefined;
        if (typeof data === 'string' && data.trim()) return data;
        if (data && typeof data === 'object' && data.message) return data.message;
    }
    return fallback;
}

export const useTeamStore = defineStore('team', () => {
    const myTeam = ref<TeamDetailDTO | null>(null);
    const teams = ref<TeamSummaryDTO[]>([]);
    const pendingInvitations = ref<TeamInvitationDTO[]>([]);
    const teamPendingInvitations = ref<TeamInvitationDTO[]>([]);
    const loading = ref(false);
    const submitting = ref(false);
    const error = ref<string | null>(null);
    const successMessage = ref<string | null>(null);

    const isLeader = computed(() => {
        const authStore = useAuthStore();
        return !!myTeam.value && !!authStore.user?.username && myTeam.value.leaderUsername === authStore.user.username;
    });

    function clearMessages() {
        error.value = null;
        successMessage.value = null;
    }

    async function syncCurrentUser() {
        const authStore = useAuthStore();
        if (!authStore.isAuthenticated) return;
        try {
            const response = await axios.get(`${API_URL}/api/user/me`);
            authStore.setUser(response.data);
            if (typeof response.data?.moneys === 'number') {
                const gameStore = useGameStore();
                gameStore.money = response.data.moneys;
            }
        } catch (err) {
            console.error('[TeamStore] Impossible de rafraîchir le profil:', err);
        }
    }

    async function fetchMyTeam() {
        const response = await axios.get<TeamDetailDTO>(`${API_URL}/api/teams/me`, { timeout: REQUEST_TIMEOUT_MS });
        myTeam.value = response.status === 204 || !response.data ? null : response.data;
    }

    async function fetchTeams() {
        const response = await axios.get<TeamSummaryDTO[]>(`${API_URL}/api/teams`, { timeout: REQUEST_TIMEOUT_MS });
        teams.value = response.data || [];
    }

    async function fetchPendingInvitations() {
        const response = await axios.get<TeamInvitationDTO[]>(`${API_URL}/api/teams/invitations`, { timeout: REQUEST_TIMEOUT_MS });
        pendingInvitations.value = response.data || [];
    }

    async function fetchTeamPendingInvitations(teamId: number) {
        const response = await axios.get<TeamInvitationDTO[]>(`${API_URL}/api/teams/${teamId}/invitations`, { timeout: REQUEST_TIMEOUT_MS });
        teamPendingInvitations.value = response.data || [];
    }

    async function refreshAll() {
        loading.value = true;
        error.value = null;
        try {
            await Promise.all([
                syncCurrentUser(),
                fetchMyTeam(),
                fetchPendingInvitations(),
                fetchTeams()
            ]);
            if (myTeam.value && isLeader.value) {
                await fetchTeamPendingInvitations(myTeam.value.id);
            } else {
                teamPendingInvitations.value = [];
            }
        } catch (err) {
            error.value = extractErrorMessage(err, 'Impossible de charger les données d\'équipe');
        } finally {
            loading.value = false;
        }
    }

    async function createTeam(name: string): Promise<boolean> {
        clearMessages();
        submitting.value = true;
        try {
            const response = await axios.post<TeamDetailDTO>(
                `${API_URL}/api/teams`,
                { name },
                { timeout: REQUEST_TIMEOUT_MS }
            );
            myTeam.value = response.data;
            successMessage.value = `Équipe "${response.data.name}" créée (-500 ✨)`;
            await Promise.all([syncCurrentUser(), fetchTeams(), fetchPendingInvitations()]);
            teamPendingInvitations.value = [];
            return true;
        } catch (err) {
            error.value = extractErrorMessage(err, 'Impossible de créer l\'équipe');
            return false;
        } finally {
            submitting.value = false;
        }
    }

    async function invitePlayer(username: string): Promise<boolean> {
        if (!myTeam.value) return false;
        clearMessages();
        submitting.value = true;
        try {
            const response = await axios.post<TeamInvitationDTO>(
                `${API_URL}/api/teams/${myTeam.value.id}/invitations`,
                { username },
                { timeout: REQUEST_TIMEOUT_MS }
            );
            successMessage.value = `Invitation envoyée à ${response.data.invitedUsername}`;
            await fetchTeamPendingInvitations(myTeam.value.id);
            return true;
        } catch (err) {
            error.value = extractErrorMessage(err, 'Impossible d\'inviter ce joueur');
            return false;
        } finally {
            submitting.value = false;
        }
    }

    async function cancelInvitation(invitationId: number): Promise<boolean> {
        if (!myTeam.value) return false;
        clearMessages();
        submitting.value = true;
        try {
            await axios.delete(
                `${API_URL}/api/teams/${myTeam.value.id}/invitations/${invitationId}`,
                { timeout: REQUEST_TIMEOUT_MS }
            );
            successMessage.value = 'Invitation annulée';
            await fetchTeamPendingInvitations(myTeam.value.id);
            return true;
        } catch (err) {
            error.value = extractErrorMessage(err, 'Impossible d\'annuler l\'invitation');
            return false;
        } finally {
            submitting.value = false;
        }
    }

    async function acceptInvitation(invitationId: number): Promise<boolean> {
        clearMessages();
        submitting.value = true;
        try {
            const response = await axios.post<TeamDetailDTO>(
                `${API_URL}/api/teams/invitations/${invitationId}/accept`,
                undefined,
                { timeout: REQUEST_TIMEOUT_MS }
            );
            myTeam.value = response.data;
            successMessage.value = `Vous avez rejoint "${response.data.name}"`;
            await Promise.all([syncCurrentUser(), fetchPendingInvitations(), fetchTeams()]);
            return true;
        } catch (err) {
            error.value = extractErrorMessage(err, 'Impossible d\'accepter l\'invitation');
            return false;
        } finally {
            submitting.value = false;
        }
    }

    async function declineInvitation(invitationId: number): Promise<boolean> {
        clearMessages();
        submitting.value = true;
        try {
            await axios.post(
                `${API_URL}/api/teams/invitations/${invitationId}/decline`,
                undefined,
                { timeout: REQUEST_TIMEOUT_MS }
            );
            successMessage.value = 'Invitation refusée';
            await fetchPendingInvitations();
            return true;
        } catch (err) {
            error.value = extractErrorMessage(err, 'Impossible de refuser l\'invitation');
            return false;
        } finally {
            submitting.value = false;
        }
    }

    async function leaveTeam(): Promise<boolean> {
        clearMessages();
        submitting.value = true;
        try {
            await axios.post(`${API_URL}/api/teams/leave`, undefined, { timeout: REQUEST_TIMEOUT_MS });
            myTeam.value = null;
            teamPendingInvitations.value = [];
            successMessage.value = 'Vous avez quitté l\'équipe';
            await Promise.all([syncCurrentUser(), fetchTeams(), fetchPendingInvitations()]);
            return true;
        } catch (err) {
            error.value = extractErrorMessage(err, 'Impossible de quitter l\'équipe');
            return false;
        } finally {
            submitting.value = false;
        }
    }

    async function renameTeam(name: string): Promise<boolean> {
        if (!myTeam.value) return false;
        clearMessages();
        submitting.value = true;
        try {
            const response = await axios.put<TeamDetailDTO>(
                `${API_URL}/api/teams/${myTeam.value.id}/name`,
                { name },
                { timeout: REQUEST_TIMEOUT_MS }
            );
            myTeam.value = response.data;
            successMessage.value = `Équipe renommée en "${response.data.name}"`;
            await Promise.all([syncCurrentUser(), fetchTeams()]);
            return true;
        } catch (err) {
            error.value = extractErrorMessage(err, 'Impossible de renommer l\'équipe');
            return false;
        } finally {
            submitting.value = false;
        }
    }

    async function kickMember(username: string): Promise<boolean> {
        if (!myTeam.value) return false;
        clearMessages();
        submitting.value = true;
        try {
            await axios.delete(
                `${API_URL}/api/teams/${myTeam.value.id}/members/${encodeURIComponent(username)}`,
                { timeout: REQUEST_TIMEOUT_MS }
            );
            successMessage.value = `${username} a été expulsé de l'équipe`;
            await Promise.all([fetchMyTeam(), fetchTeams()]);
            return true;
        } catch (err) {
            error.value = extractErrorMessage(err, 'Impossible d\'expulser ce membre');
            return false;
        } finally {
            submitting.value = false;
        }
    }

    async function transferLeadership(newLeaderUsername: string): Promise<boolean> {
        if (!myTeam.value) return false;
        clearMessages();
        submitting.value = true;
        try {
            const response = await axios.post<TeamDetailDTO>(
                `${API_URL}/api/teams/${myTeam.value.id}/transfer-leadership`,
                { newLeaderUsername },
                { timeout: REQUEST_TIMEOUT_MS }
            );
            myTeam.value = response.data;
            teamPendingInvitations.value = [];
            successMessage.value = `Rôle de chef transféré à ${newLeaderUsername}`;
            await Promise.all([syncCurrentUser(), fetchTeams()]);
            return true;
        } catch (err) {
            error.value = extractErrorMessage(err, 'Impossible de transférer le rôle de chef');
            return false;
        } finally {
            submitting.value = false;
        }
    }

    async function disbandTeam(): Promise<boolean> {
        if (!myTeam.value) return false;
        clearMessages();
        submitting.value = true;
        try {
            await axios.delete(`${API_URL}/api/teams/${myTeam.value.id}`, { timeout: REQUEST_TIMEOUT_MS });
            myTeam.value = null;
            teamPendingInvitations.value = [];
            successMessage.value = 'Équipe dissoute';
            await Promise.all([syncCurrentUser(), fetchTeams(), fetchPendingInvitations()]);
            return true;
        } catch (err) {
            error.value = extractErrorMessage(err, 'Impossible de dissoudre l\'équipe');
            return false;
        } finally {
            submitting.value = false;
        }
    }

    function reset() {
        myTeam.value = null;
        teams.value = [];
        pendingInvitations.value = [];
        teamPendingInvitations.value = [];
        loading.value = false;
        submitting.value = false;
        error.value = null;
        successMessage.value = null;
    }

    return {
        myTeam,
        teams,
        pendingInvitations,
        teamPendingInvitations,
        loading,
        submitting,
        error,
        successMessage,
        isLeader,
        clearMessages,
        fetchMyTeam,
        fetchTeams,
        fetchPendingInvitations,
        fetchTeamPendingInvitations,
        refreshAll,
        createTeam,
        invitePlayer,
        cancelInvitation,
        acceptInvitation,
        declineInvitation,
        leaveTeam,
        renameTeam,
        kickMember,
        transferLeadership,
        disbandTeam,
        reset
    };
});
