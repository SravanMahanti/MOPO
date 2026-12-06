import { create } from "zustand";
import type { User } from "@/lib/types";

/**
 * Phase 1: the auth token lives ONLY in an HttpOnly cookie set by the backend
 * — never in localStorage (XSS could steal it) and never in this store.
 * This store keeps just the current user (in memory only): a page reload
 * re-hydrates it from GET /api/v1/auth/me via rehydrateSession() in lib/api.
 *
 * N5: `hydrated` tracks whether that re-hydration has finished. Until it
 * is true, the session state is UNKNOWN — components must not render the
 * signed-out UI ("Sign in", hidden owner controls) as if the visitor were
 * anonymous, or the header and owner buttons flicker on every reload
 * (and stay wrong for minutes while a cold backend wakes).
 */
interface AuthState {
  user: User | null;
  isAuthenticated: boolean;
  hydrated: boolean;
  setAuth: (user: User) => void;
  /** Update the stored user without touching the session (e.g. profile edit). */
  setUser: (user: User) => void;
  clearAuth: () => void;
  setHydrated: (hydrated: boolean) => void;
}

export const useAuthStore = create<AuthState>()((set) => ({
  user: null,
  isAuthenticated: false,
  hydrated: false,
  setAuth: (user) => set({ user, isAuthenticated: true, hydrated: true }),
  setUser: (user) => set({ user }),
  clearAuth: () => set({ user: null, isAuthenticated: false, hydrated: true }),
  setHydrated: (hydrated) => set({ hydrated }),
}));
