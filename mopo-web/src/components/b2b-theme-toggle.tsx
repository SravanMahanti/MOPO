"use client";

import { useEffect, useState } from "react";
import { Moon, Sun } from "lucide-react";
import { useB2BThemeStore } from "@/stores/b2b-theme-store";
import { cn } from "@/lib/utils";

export function B2BThemeToggle() {
  const { theme, setTheme } = useB2BThemeStore();
  const [mounted, setMounted] = useState(false);

  useEffect(() => {
    setMounted(true);
  }, []);

  const handleToggle = () => {
    const newTheme = theme === "light" ? "dark" : "light";
    setTheme(newTheme);
    const dataThemeValue = newTheme === "light" ? "light" : "dark-red";
    document.documentElement.setAttribute("data-theme", dataThemeValue);
  };

  if (!mounted) {
    return (
      <button
        className="flex items-center gap-2 rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] px-3 py-2 text-sm text-[var(--mopo-text-primary)] transition-colors hover:bg-[var(--mopo-primary)] hover:text-white"
        aria-label="Toggle theme"
        disabled
      >
        <Sun className="h-4 w-4" />
      </button>
    );
  }

  return (
    <button
      onClick={handleToggle}
      className={cn(
        "flex items-center gap-2 rounded-lg border border-[var(--mopo-border)] px-3 py-2 text-sm transition-colors w-full",
        theme === "light"
          ? "bg-blue-50 text-blue-700 hover:bg-blue-100 border-blue-200"
          : "bg-gray-800/50 text-gray-200 hover:bg-gray-700/50 border-gray-600"
      )}
      aria-label={`Switch to ${theme === "light" ? "dark" : "light"} theme`}
      title={`Switch to ${theme === "light" ? "dark" : "light"} theme`}
    >
      <div className="flex-1 flex items-center gap-2 justify-center">
        {theme === "light" ? (
          <>
            <Sun className="h-4 w-4" />
            <span className="hidden sm:inline text-xs font-medium">Light</span>
          </>
        ) : (
          <>
            <Moon className="h-4 w-4" />
            <span className="hidden sm:inline text-xs font-medium">Dark</span>
          </>
        )}
      </div>
    </button>
  );
}
