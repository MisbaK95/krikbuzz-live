import axios from 'axios';

export interface Session { token: string; user: { id: number; name: string; email: string; role: string } }
const KEY = 'krikbuzz.session';
const isSession = (s: any): s is Session => typeof s?.token === 'string' && typeof s?.user?.name === 'string';
export const loadSession = (): Session | null => {
  try {
    const s = JSON.parse(localStorage.getItem(KEY) ?? 'null');
    return isSession(s) ? s : null;
  } catch {
    return null; // corrupt or blocked storage means logged out, not a blank screen
  }
};
export const readCache = <T>(key: string): T | null => {
  try { return JSON.parse(localStorage.getItem(`krikbuzz.${key}`) ?? 'null'); } catch { return null; }
};
export const writeCache = (key: string, value: unknown) => {
  try { localStorage.setItem(`krikbuzz.${key}`, JSON.stringify(value)); } catch { /* storage full or blocked */ }
};
export const saveSession = (s: Session) => {
  if (!isSession(s)) throw new Error('Unexpected response from the server'); // e.g. an HTML page instead of JSON
  localStorage.setItem(KEY, JSON.stringify(s));
};
export const clearSession = () => localStorage.removeItem(KEY);

// Backend origin. Empty means "same origin" (local dev, Docker). Tolerates a missing https://, a trailing slash or /api.
const API_URL = (import.meta.env.VITE_API_URL || '')
  .trim()
  .replace(/\/+$/, '')
  .replace(/\/api$/, '')
  .replace(/^(?!https?:\/\/)(?=.)/, 'https://');

// Vercel cannot proxy our WebSocket, so it has to connect to the backend directly.
export const WS_URL = `${(API_URL || location.origin).replace(/^http/, 'ws')}/ws`;

export const api = axios.create({
  baseURL: API_URL ? `${API_URL}/api` : '/api',
  timeout: 10_000
});
api.interceptors.request.use((config) => {
  const session = loadSession();
  if (session) config.headers.Authorization = `Bearer ${session.token}`;
  return config;
});
api.interceptors.response.use(undefined, (error) => {
  if (error.response?.status === 401 && loadSession()) {
    clearSession();
    window.location.assign('/login');
  }
  return Promise.reject(error);
});
// Always returns a string: rendering an object (hosting platforms send { error: { code, message } }) crashes React.
export const message = (e: unknown): string => {
  const error = axios.isAxiosError(e) ? e.response?.data?.error : null;
  return typeof error === 'string' && error ? error : 'Could not reach the server. Try again.';
};