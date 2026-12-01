/* Aider par l'IA pour structurer et faire fonctionner correctement */
import axios from 'axios';
import { useServerStore } from '../stores/common/serverStore';
import { useAuthStore } from '../stores/auth';
import { useAppStore } from '../stores/app';

export function setupAxiosInterceptors() {

    axios.interceptors.request.use((config) => {
        const token = localStorage.getItem('token');
        if (token) {
            config.headers.Authorization = `Bearer ${token}`;
        }
        return config;
    });

    axios.interceptors.response.use(
        (response) => {
            const serverStore = useServerStore();
            serverStore.reportSuccess();
            return response;
        },
        (error) => {
            const serverStore = useServerStore();

            if (!error.response) {
                serverStore.reportFailure();
            } else {
                const status = error.response.status;
                const requestUrl: string = error.config?.url || '';

                if (status === 401 && !requestUrl.includes('/api/auth/login')) {
                    const authStore = useAuthStore();
                    if (authStore.isAuthenticated) {
                        authStore.logout();
                        const appStore = useAppStore();
                        appStore.showAuth = true;
                    }
                } else if (status === 403) {
                    console.warn('[Auth] Accès refusé (403) sur', requestUrl);
                } else if (status >= 500) {
                    serverStore.reportFailure();
                }
            }

            return Promise.reject(error);
        }
    );

    console.log('[ServerSecurity] Intercepteurs Axios configurés.');
}
