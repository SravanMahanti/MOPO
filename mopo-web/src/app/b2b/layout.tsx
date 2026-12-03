"use client";

import { useEffect, useState } from "react";
import { usePathname, useRouter } from "next/navigation";
import { B2BSidebar } from "@/components/b2b-sidebar";
import { useB2BThemeStore } from "@/stores/b2b-theme-store";
import { useAuthStore } from "@/stores/auth-store";
import { rehydrateSession } from "@/lib/api";

export default function B2BLayout({ children }: { children: React.ReactNode }) {
  const theme = useB2BThemeStore((s) => s.theme);
  const isAuthenticated = useAuthStore((s) => s.isAuthenticated);
  const router = useRouter();
  const pathname = usePathname();
  const [checked, setChecked] = useState(false);

  useEffect(() => {
    // Phase 1: the session lives in an HttpOnly cookie, not in the store, so a
    // page reload starts with an empty store — re-hydrate from /api/v1/auth/me
    // (silently refreshes first if the access cookie expired). No valid
    // session → redirect to sign in.
    let cancelled = false;
    rehydrateSession().then((ok) => {
      if (cancelled) return;
      setChecked(true);
      if (!ok) {
        const q = new URLSearchParams({
          type: "b2b",
          redirect: pathname || "/b2b/dashboard",
        });
        router.replace(`/auth/login?${q.toString()}`);
      }
    });
    return () => {
      cancelled = true;
    };
  }, [router, pathname]);

  useEffect(() => {
    // Apply B2B theme to document root
    const themeToApply = theme === "light" ? "light" : "dark-red";
    document.documentElement.setAttribute("data-theme", themeToApply);
  }, [theme]);

  if (!checked || !isAuthenticated) {
    return (
      <div className="flex min-h-screen items-center justify-center text-[var(--mopo-text-secondary)]">
        Redirecting to sign in…
      </div>
    );
  }

  return (
    <div className="flex min-h-screen">
      <B2BSidebar />
      <main className="flex-1 overflow-x-hidden">
        <div className="mx-auto max-w-7xl px-4 py-6 md:px-8 md:py-8 md:pl-8 pl-16">
          {children}
        </div>
      </main>
    </div>
  );
}
