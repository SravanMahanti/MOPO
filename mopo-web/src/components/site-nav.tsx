"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { Menu, X, Search, LogOut, Clapperboard } from "lucide-react";
import { logout, rehydrateSession } from "@/lib/api";
import { useAuthStore } from "@/stores/auth-store";

const NAV_LINKS = [
  { label: "Movies", href: "/#movies" },
  { label: "Promotions", href: "/#promotions" },
  { label: "OTT Releases", href: "/ott-releases" },
  { label: "Reviews", href: "/#reviews" },
  { label: "Telugu", href: "/#movies" },
];

export function SiteNav() {
  const [menuOpen, setMenuOpen] = useState(false);
  const [query, setQuery] = useState("");
  const router = useRouter();
  const pathname = usePathname();
  const { user, isAuthenticated, hydrated } = useAuthStore();

  useEffect(() => {
    void rehydrateSession();
  }, []);

  const submitSearch = (e?: React.FormEvent) => {
    e?.preventDefault();
    const q = query.trim();
    setMenuOpen(false);
    router.push(q ? `/b2c/discover?q=${encodeURIComponent(q)}` : "/b2c/discover");
  };

  const homeHref = isAuthenticated && user?.role === "B2B_USER" ? "/b2b/dashboard" : "/b2c/profile";

  return (
    <header className="sticky top-0 z-50 border-b border-[#2A2A2A] bg-[#0A0A0A]/95 backdrop-blur">
      <div className="mx-auto flex h-14 max-w-7xl items-center gap-2 px-4 md:h-16">
        <Link href="/" className="flex shrink-0 items-center gap-2" aria-label="MOPO home">
          <Clapperboard className="h-6 w-6 text-[#E50914]" />
          <span className="font-display text-2xl font-black tracking-tight text-[#F5F1E8]">
            MO<span className="text-[#E50914]">PO</span>
          </span>
        </Link>

        <nav className="ml-4 hidden items-center gap-6 md:flex" aria-label="Primary">
          {NAV_LINKS.map((link) => (
            <Link
              key={labelKey(link)}
              href={link.href}
              className="text-sm font-medium text-[#A8A29A] transition-colors hover:text-[#F5F1E8]"
            >
              {link.label}
            </Link>
          ))}
        </nav>

        <div className="ml-auto flex items-center gap-2">
          <form
            onSubmit={submitSearch}
            className="hidden items-center md:flex"
            role="search"
          >
            <div className="relative">
              <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-[#A8A29A]" />
              <input
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                placeholder="Search movies…"
                aria-label="Search movies"
                className="h-9 w-44 rounded-full border border-[#2A2A2A] bg-[#1A1A1A] pl-9 pr-3 text-sm text-[#F5F1E8] placeholder:text-[#A8A29A] focus:border-[#E50914] focus:outline-none lg:w-56"
              />
            </div>
          </form>

          <Link
            href="/b2b/dashboard"
            className="flex h-9 items-center rounded-full bg-[#E50914] px-3 text-sm font-semibold text-white transition-colors hover:bg-[#B30710] sm:px-4"
          >
            For Studios
          </Link>

          {/* N5: until hydration finishes the session state is unknown —
              never show "Sign in" to a signed-in visitor while /auth/me is
              still in flight (cold backend: minutes). A neutral pill
              holds the space instead — on mobile too, so the header does
              not shift when the sign-in link appears. */}
          {!hydrated ? (
            <span
              aria-hidden="true"
              className="h-9 w-14 rounded-full bg-[#1A1A1A] sm:w-20"
            />
          ) : isAuthenticated && user ? (
            <>
              <Link
                href={homeHref}
                className="hidden h-9 items-center rounded-full border border-[#2A2A2A] bg-[#1A1A1A] px-3 text-sm font-medium text-[#F5F1E8] transition-colors hover:border-[#E50914] sm:flex"
              >
                {user.name?.split(" ")[0] ?? "My account"}
              </Link>
              <button
                type="button"
                onClick={() => void logout().then(() => router.push("/"))}
                aria-label="Sign out"
                className="hidden h-9 w-9 items-center justify-center rounded-full text-[#A8A29A] transition-colors hover:text-[#F5F1E8] sm:flex"
              >
                <LogOut className="h-4 w-4" />
              </button>
            </>
          ) : (
            // Mobile sign-in entry: the header link used to be
            // `hidden sm:flex`, so on a phone there was no sign-in
            // affordance in the header at all — only the hamburger
            // menu, and only after hydration. Desktop shows it in the
            // header; mobile does now too.
            <Link
              href="/auth/login"
              className="flex h-9 items-center rounded-full px-2 text-sm font-medium text-[#F5F1E8] transition-colors hover:text-[#E8B84B] sm:px-3"
            >
              Sign in
            </Link>
          )}

          <button
            type="button"
            onClick={() => setMenuOpen((v) => !v)}
            aria-label={menuOpen ? "Close menu" : "Open menu"}
            aria-expanded={menuOpen}
            className="flex h-9 w-9 items-center justify-center rounded-full text-[#F5F1E8] transition-colors hover:bg-[#1A1A1A] md:hidden"
          >
            {menuOpen ? <X className="h-5 w-5" /> : <Menu className="h-5 w-5" />}
          </button>
        </div>
      </div>

      {menuOpen && (
        <div className="border-t border-[#2A2A2A] bg-[#0A0A0A] px-4 pb-4 pt-3 md:hidden">
          <form onSubmit={submitSearch} role="search" className="relative">
            <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-[#A8A29A]" />
            <input
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Search movies…"
              aria-label="Search movies"
              className="h-10 w-full rounded-full border border-[#2A2A2A] bg-[#1A1A1A] pl-9 pr-3 text-sm text-[#F5F1E8] placeholder:text-[#A8A29A] focus:border-[#E50914] focus:outline-none"
            />
          </form>
          <nav className="mt-3 flex flex-col" aria-label="Mobile">
            {NAV_LINKS.map((link) => (
              <Link
                key={labelKey(link)}
                href={link.href}
                onClick={() => setMenuOpen(false)}
                className="rounded-lg px-2 py-2.5 text-base font-medium text-[#F5F1E8] transition-colors hover:bg-[#1A1A1A]"
              >
                {link.label}
              </Link>
            ))}
            {!hydrated ? null : !isAuthenticated ? (
              <Link
                href="/auth/login"
                onClick={() => setMenuOpen(false)}
                className="rounded-lg px-2 py-2.5 text-base font-medium text-[#F5F1E8] transition-colors hover:bg-[#1A1A1A]"
              >
                Sign in
              </Link>
            ) : null}
            <Link
              href="/b2c/discover"
              onClick={() => setMenuOpen(false)}
              className="rounded-lg px-2 py-2.5 text-base font-medium text-[#E8B84B] transition-colors hover:bg-[#1A1A1A]"
            >
              Browse all movies
            </Link>
          </nav>
        </div>
      )}
    </header>
  );
}

function labelKey(link: { label: string; href: string }) {
  return `${link.label}-${link.href}`;
}
