function resolveApiUrl(): string {
  const configured = import.meta.env.VITE_API_URL?.trim();
  if (configured) {
    return configured.replace(/\/+$/, '');
  }
  if (import.meta.env.DEV) {
    console.warn('[env] VITE_API_URL non défini, fallback dev vers http://localhost:8080');
    return 'http://localhost:8080';
  }
  if (typeof window !== 'undefined' && window.location?.origin) {
    console.error('[env] VITE_API_URL non défini en production, fallback vers window.location.origin');
    return window.location.origin;
  }
  throw new Error('VITE_API_URL est requis');
}

function resolveWsUrl(): string {
  const configured = import.meta.env.VITE_WS_URL?.trim();
  if (configured) {
    return configured;
  }
  if (import.meta.env.DEV) {
    console.warn('[env] VITE_WS_URL non défini, fallback dev vers ws://localhost:8080/ws');
    return 'ws://localhost:8080/ws';
  }
  if (typeof window !== 'undefined' && window.location?.host) {
    const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
    console.error('[env] VITE_WS_URL non défini en production, fallback vers même hôte /ws');
    return `${protocol}//${window.location.host}/ws`;
  }
  throw new Error('VITE_WS_URL est requis');
}

export const API_URL = resolveApiUrl();
export const WS_URL = resolveWsUrl();
