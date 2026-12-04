import { create } from "zustand";
import { persist } from "zustand/middleware";

export type ThemeId = "dark-red" | "dark-blue" | "dark-purple" | "light" | "ocean";

export interface ThemeOption {
  id: ThemeId;
  name: string;
  preview: string;
}

export const themes: ThemeOption[] = [
  { id: "dark-red", name: "Bold Premiere", preview: "linear-gradient(135deg, #E50914, #E8B84B)" },
  { id: "dark-blue", name: "Ocean Night", preview: "linear-gradient(135deg, #1565c0, #64b5f6)" },
  { id: "dark-purple", name: "Midnight Violet", preview: "linear-gradient(135deg, #7c4dff, #ea80fc)" },
  { id: "light", name: "Light", preview: "linear-gradient(135deg, #d32f2f, #ff9800)" },
  { id: "ocean", name: "Ocean Teal", preview: "linear-gradient(135deg, #00897b, #4dd0e1)" },
];

interface ThemeState {
  theme: ThemeId;
  setTheme: (theme: ThemeId) => void;
}

export const useThemeStore = create<ThemeState>()(
  persist(
    (set) => ({
      theme: "dark-red",
      setTheme: (theme) => {
        document.documentElement.setAttribute("data-theme", theme);
        set({ theme });
      },
    }),
    { name: "mopo-theme" }
  )
);
