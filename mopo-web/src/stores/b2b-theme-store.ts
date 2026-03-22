import { create } from "zustand";
import { persist } from "zustand/middleware";

export type B2BThemeMode = "light" | "dark";

interface B2BThemeState {
  theme: B2BThemeMode;
  setTheme: (theme: B2BThemeMode) => void;
  toggleTheme: () => void;
}

export const useB2BThemeStore = create<B2BThemeState>()(
  persist(
    (set, get) => ({
      theme: "light",
      setTheme: (theme: B2BThemeMode) => {
        set({ theme });
      },
      toggleTheme: () => {
        const current = get().theme;
        const next = current === "light" ? "dark" : "light";
        set({ theme: next });
      },
    }),
    { name: "mopo-b2b-theme" }
  )
);
