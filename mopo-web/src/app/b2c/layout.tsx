"use client";

import { useEffect } from "react";
import { B2CNavbar } from "@/components/b2c-navbar";
import { rehydrateSession } from "@/lib/api";

export default function B2CLayout({ children }: { children: React.ReactNode }) {
  useEffect(() => {
    // B2C always uses dark-red theme
    document.documentElement.setAttribute("data-theme", "dark-red");
    // Phase 1: the session lives in an HttpOnly cookie; re-hydrate the
    // in-memory user after a reload so the navbar shows the signed-in state.
    // Quiet no-op for anonymous visitors.
    void rehydrateSession();
  }, []);

  return (
    <div className="min-h-screen">
      <B2CNavbar />
      <main className="mx-auto max-w-7xl px-4 py-6 pb-24 md:pb-8">
        {children}
      </main>
    </div>
  );
}
