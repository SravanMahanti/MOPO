"use client";

import { useState, useRef, useEffect } from "react";
import { Palette } from "lucide-react";
import { useThemeStore, themes, type ThemeId } from "@/stores/theme-store";
import { cn } from "@/lib/utils";

export function ThemeSwitcher() {
  const [open, setOpen] = useState(false);
  const { theme, setTheme } = useThemeStore();
  const ref = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const handler = (e: MouseEvent) => {
      if (ref.current && !ref.current.contains(e.target as Node)) setOpen(false);
    };
    document.addEventListener("mousedown", handler);
    return () => document.removeEventListener("mousedown", handler);
  }, []);

  return (
    <div ref={ref} className="relative">
      <button
        onClick={() => setOpen(!open)}
        className="flex items-center gap-2 rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] px-3 py-2 text-sm text-[var(--mopo-text-primary)] transition-colors hover:bg-[var(--mopo-primary)] hover:text-white"
        aria-label="Change theme"
        aria-haspopup="true"
        aria-expanded={open}
      >
        <Palette className="h-4 w-4" />
        <span className="hidden sm:inline">Theme</span>
      </button>
      {open && (
        <div className="absolute right-0 top-full z-50 mt-2 min-w-[200px] rounded-xl border border-[var(--mopo-border)] bg-[var(--mopo-dropdown-bg)] p-2 shadow-xl animate-in fade-in slide-in-from-top-2">
          {themes.map((t) => (
            <button
              key={t.id}
              onClick={() => { setTheme(t.id); setOpen(false); }}
              className={cn(
                "flex w-full items-center gap-3 rounded-lg px-3 py-2.5 text-sm transition-colors",
                theme === t.id
                  ? "bg-[var(--mopo-primary)] text-white"
                  : "text-[var(--mopo-text-primary)] hover:bg-[var(--mopo-input-bg)]"
              )}
            >
              <div className="h-6 w-6 rounded-full border-2 border-white/30 shrink-0" style={{ background: t.preview }} />
              <span className="font-medium">{t.name}</span>
            </button>
          ))}
        </div>
      )}
    </div>
  );
}
