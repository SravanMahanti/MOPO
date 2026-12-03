import { create } from "zustand";
import type { User } from "@/lib/types";

/**
 * Phase 1: the auth token lives ONLY in an HttpOnly cookie set by the backend
 * — never in localStorage (XSS could steal it) and never in this store.
 * This store keeps just the current user (in memory only): a page reload
 * re-hydrates it from GET /api/v1/auth/me via rehydrateSession() in lib/api.
 */
interface AuthState {
  user: User | null;
  isAuthenticated: boolean;
  setAuth: (user: User) => void;
  /** Update the stored user without touching the session (e.g. profile edit). */
  setUser: (user: User) => void;
  clearAuth: () => void;
}

export const useAuthStore = create<AuthState>()((set) => ({
  user: null,
  isAuthenticated: false,
  setAuth: (user) => set({ user, isAuthenticated: true }),
  setUser: (user) => set({ user }),
  clearAuth: () => set({ user: null, isAuthenticated: false }),
}));
