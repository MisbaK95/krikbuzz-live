import axios from 'axios';

export interface Session { token: string; user: { id: number; name: string; email: string; role: string } }
const KEY = 'krikbuzz.session';
export const loadSession = (): Session | null => {
  try {
    return JSON.parse(localStorage.getItem(KEY) ?? 'null');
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
export const saveSession = (s: Session) => localStorage.setItem(KEY, JSON.stringify(s));
export const clearSession = () => localStorage.removeItem(KEY);

const API_URL = import.meta.env.VITE_API_URL || '';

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
export const message = (e: unknown) =>
  (axios.isAxiosError(e) && e.response?.data?.error) || 'Could not reach the server. Try again.';
