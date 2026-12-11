"use client";

import { useState } from "react";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useQuery } from "@tanstack/react-query";
import {
  Film, Search, Bell, Compass, Trophy, Users, Heart, Bookmark,
  Award, Menu, X, Home, User as UserIcon, LogIn, LogOut, Sparkles, Brain, Shield, TrendingUp, List,
  Swords, BarChart3, Star, Link2, Tv
} from "lucide-react";
import { cn } from "@/lib/utils";
import { logout, publicGet } from "@/lib/api";
import type { ApiResponse } from "@/lib/types";
import { ThemeSwitcher } from "./theme-switcher";
import { Avatar } from "./ui/avatar";
import { useAuthStore } from "@/stores/auth-store";

const navLinks = [
  { label: "Discover", href: "/b2c/discover", icon: Compass, description: "Find movies & recommendations" },
  { label: "OTT Releases", href: "/ott-releases", icon: Tv, description: "This week's Telugu OTT premieres by platform" },
  { label: "AI Studio", href: "/b2c/ai/mood-journey", icon: Brain, description: "Mood Journey, Spoiler Shield & Scene Vibes" },
  { label: "Community", href: "/b2c/community", icon: Users, description: "Discussions, polls, Movie Lover theories & feed" },
  { label: "My Movies", href: "/b2c/favorites", icon: Heart, description: "Watchlist, favorites, lists & stats" },
  { label: "Arena", href: "/b2c/campaigns", icon: Swords, description: "Campaigns, leaderboard & rewards" },
];

const aiSubmenu = [
  { label: "Mood Journey", href: "/b2c/ai/mood-journey", icon: Brain },
  { label: "Spoiler Shield", href: "/b2c/ai/spoiler-shield", icon: Shield },
  { label: "Scene Vibes", href: "/b2c/ai/scene-vibes", icon: TrendingUp },
];

const myMoviesSubmenu = [
  { label: "Favorites", href: "/b2c/favorites", icon: Heart },
  { label: "Watchlist", href: "/b2c/watchlist", icon: Bookmark },
  { label: "My Lists", href: "/b2c/lists", icon: List },
  { label: "Watch Stats", href: "/b2c/stats", icon: BarChart3 },
];

const arenaSubmenu = [
  { label: "Campaigns", href: "/b2c/campaigns", icon: Trophy },
  { label: "Leaderboard", href: "/b2c/leaderboard", icon: Award },
  { label: "Rewards", href: "/b2c/rewards", icon: Star },
];

const mobileTabLinks = [
  { label: "Home", href: "/", icon: Home },
  { label: "Discover", href: "/b2c/discover", icon: Compass },
  { label: "AI", href: "/b2c/ai/mood-journey", icon: Brain },
  { label: "Community", href: "/b2c/community", icon: Users },
  { label: "My Movies", href: "/b2c/favorites", icon: Heart },
];

export function B2CNavbar() {
  const [menuOpen, setMenuOpen] = useState(false);
  const [searchOpen, setSearchOpen] = useState(false);
  const [hoveredMenu, setHoveredMenu] = useState<string | null>(null);
  const [query, setQuery] = useState("");
  const pathname = usePathname();
  const router = useRouter();
  const { user, hydrated } = useAuthStore();

  // Real unread count from GET /api/v1/notifications/count — the old
  // hardcoded "3" is gone. publicGet never redirects: anonymous visitors
  // get unreadCount 0 from the backend and no badge renders. The bell
  // still links to /b2c/notifications for signed-in users.
  const { data: unreadData } = useQuery({
    queryKey: ["unread-notifications"],
    queryFn: () =>
      publicGet<ApiResponse<{ unreadCount: number }>>("/api/v1/notifications/count"),
    refetchInterval: 60_000,
    staleTime: 30_000,
  });
  const unreadCount = unreadData?.data?.unreadCount ?? 0;

  // Header search was dead (bare input, no submit handler): Enter did
  // nothing. Same behaviour as the homepage nav (site-nav.tsx) — go to
  // Discover with ?q=, where the in-page search filters live.
  const submitSearch = (e?: React.FormEvent) => {
    e?.preventDefault();
    const q = query.trim();
    setMenuOpen(false);
    setSearchOpen(false);
    router.push(q ? `/b2c/discover?q=${encodeURIComponent(q)}` : "/b2c/discover");
  };

  const isActive = (href: string) => pathname === href || (href !== "/" && pathname.startsWith(href));

  const isAiActive = ["/b2c/ai/mood-journey", "/b2c/ai/spoiler-shield", "/b2c/ai/scene-vibes"].some(h => isActive(h));
  const isMyMoviesActive = ["/b2c/favorites", "/b2c/watchlist", "/b2c/lists", "/b2c/stats"].some(h => isActive(h));
  const isArenaActive = ["/b2c/campaigns", "/b2c/leaderboard", "/b2c/rewards"].some(h => isActive(h));

  const getSubmenu = (label: string) => {
    if (label === "AI Studio") return aiSubmenu;
    if (label === "My Movies") return myMoviesSubmenu;
    if (label === "Arena") return arenaSubmenu;
    return null;
  };

  const isGroupActive = (label: string) => {
    if (label === "AI Studio") return isAiActive;
    if (label === "My Movies") return isMyMoviesActive;
    if (label === "Arena") return isArenaActive;
    return false;
  };

  return (
    <>
      {/* Top navbar */}
      <header className="sticky top-0 z-40 border-b border-[var(--mopo-border)] bg-gradient-to-r from-[var(--mopo-navbar-start)] to-[var(--mopo-navbar-end)] backdrop-blur-xl">
        <div className="mx-auto flex h-16 max-w-7xl items-center gap-4 px-4">
          {/* Brand */}
          <Link href="/" className="flex items-center gap-2 shrink-0">
            <Film className="h-7 w-7 text-[var(--mopo-primary)]" />
            <div className="hidden sm:flex flex-col">
              <span className="text-xl font-extrabold tracking-tight leading-none">
                MO<span className="text-[var(--mopo-primary)]">PO</span>
              </span>
              <span className="text-[8px] font-medium text-[var(--mopo-muted)] tracking-wider uppercase -mt-0.5">Film Intelligence</span>
            </div>
          </Link>

          {/* Desktop nav links — simplified to 4 */}
          <nav className="hidden md:flex items-center gap-1 flex-1">
            {navLinks.map((link) => {
              const submenu = getSubmenu(link.label);
              const groupActive = isGroupActive(link.label);
              const active = submenu ? groupActive : isActive(link.href);

              if (submenu) {
                return (
                  <div
                    key={link.label}
                    className="relative group"
                    onMouseEnter={() => setHoveredMenu(link.label)}
                    onMouseLeave={() => setHoveredMenu(null)}
                  >
                    <Link
                      href={link.href}
                      className={cn(
                        "flex items-center gap-1.5 rounded-lg px-3 py-2 text-sm font-medium transition-colors",
                        active
                          ? "bg-[var(--mopo-primary)]/20 text-[var(--mopo-primary)]"
                          : "text-[var(--mopo-text-secondary)] hover:text-[var(--mopo-text-primary)] hover:bg-white/5"
                      )}
                    >
                      <link.icon className="h-4 w-4" />
                      {link.label}
                    </Link>
                    <div className="absolute left-0 top-full hidden group-hover:block pt-2">
                      <div className="rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-dropdown-bg)] shadow-xl overflow-hidden min-w-[160px]">
                        {submenu.map((sub) => (
                          <Link
                            key={sub.href}
                            href={sub.href}
                            className={cn(
                              "flex items-center gap-2 px-4 py-2.5 text-sm font-medium transition-colors border-b border-[var(--mopo-border)] last:border-b-0",
                              isActive(sub.href)
                                ? "bg-[var(--mopo-primary)]/20 text-[var(--mopo-primary)]"
                                : "text-[var(--mopo-text-secondary)] hover:text-white hover:bg-white/5"
                            )}
                          >
                            <sub.icon className="h-4 w-4" />
                            {sub.label}
                          </Link>
                        ))}
                      </div>
                    </div>
                  </div>
                );
              }

              return (
                <Link
                  key={link.href}
                  href={link.href}
                  className={cn(
                    "flex items-center gap-1.5 rounded-lg px-3 py-2 text-sm font-medium transition-colors",
                    active
                      ? "bg-[var(--mopo-primary)]/20 text-white"
                      : "text-[var(--mopo-text-secondary)] hover:text-[var(--mopo-text-primary)] hover:bg-white/5"
                  )}
                >
                  <link.icon className="h-4 w-4" />
                  {link.label}
                </Link>
              );
            })}
          </nav>

          {/* Search */}
          <div className={cn("hidden md:flex items-center", searchOpen && "!flex")}>
            <form onSubmit={submitSearch} role="search" className="relative">
              <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-[var(--mopo-muted)]" />
              <input
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                placeholder="Search movies..."
                aria-label="Search movies"
                className="h-9 w-60 rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] pl-9 pr-3 text-sm text-[var(--mopo-text-primary)] placeholder:text-[var(--mopo-muted)] focus:border-[var(--mopo-primary)] focus:outline-none focus:ring-1 focus:ring-[var(--mopo-primary)]"
              />
            </form>
          </div>

          {/* Right actions */}
          <div className="flex items-center gap-2 ml-auto">
            <button onClick={() => setSearchOpen(!searchOpen)} className="md:hidden p-2 text-[var(--mopo-muted)] hover:text-white">
              <Search className="h-5 w-5" />
            </button>

            <ThemeSwitcher />

            <Link href="/b2c/notifications" className="relative p-2 text-[var(--mopo-muted)] hover:text-white transition-colors" aria-label={`Notifications${unreadCount > 0 ? `, ${unreadCount} unread` : ""}`}>
              <Bell className="h-5 w-5" />
              {unreadCount > 0 && (
                <span className="absolute -top-0.5 -right-0.5 flex h-4 min-w-4 items-center justify-center rounded-full bg-[var(--mopo-primary)] px-1 text-[10px] font-bold text-white">
                  {unreadCount > 99 ? "99+" : unreadCount}
                </span>
              )}
            </Link>

            {/* N5: while hydration is pending the session is unknown — hold
                the avatar's space with a neutral circle instead of
                rendering nothing and shifting the header when the user
                arrives. */}
            {!hydrated ? (
              <span aria-hidden="true" className="h-8 w-8 rounded-full bg-[var(--mopo-input-bg)]" />
            ) : user ? (
              <div className="relative group">
                <button className="flex items-center gap-2">
                  <Avatar name={user.name} size="sm" />
                </button>
                <div className="absolute right-0 top-full hidden group-hover:block pt-2">
                  <div className="rounded-xl border border-[var(--mopo-border)] bg-[var(--mopo-dropdown-bg)] p-2 shadow-xl min-w-[180px]">
                    <div className="px-3 py-2 border-b border-[var(--mopo-border)] mb-1">
                      <p className="text-sm font-medium text-[var(--mopo-text-primary)]">{user.name}</p>
                      <p className="text-xs text-[var(--mopo-muted)]">{user.email}</p>
                    </div>
                    <Link href="/b2c/profile" className="flex items-center gap-2 rounded-lg px-3 py-2 text-sm text-[var(--mopo-text-secondary)] hover:bg-white/5 hover:text-white">
                      <UserIcon className="h-4 w-4" /> Profile
                    </Link>
                    <Link href="/b2c/rewards" className="flex items-center gap-2 rounded-lg px-3 py-2 text-sm text-[var(--mopo-text-secondary)] hover:bg-white/5 hover:text-white">
                      <Award className="h-4 w-4" /> Rewards
                    </Link>
                    <button onClick={() => void logout()} className="flex w-full items-center gap-2 rounded-lg px-3 py-2 text-sm text-red-400 hover:bg-red-500/10">
                      <LogOut className="h-4 w-4" /> Logout
                    </button>
                  </div>
                </div>
              </div>
            ) : (
              // Mobile sign-in entry: B2C pages had NO sign-in affordance
              // at all — no header link, no menu link, no tab. Desktop
              // fans sign in from the homepage header; B2C fans get the
              // same entry here, on all widths. Gated on hydration (N5):
              // never show "Sign in" while the session state is unknown.
              <Link
                href="/auth/login"
                className="flex h-9 items-center rounded-lg px-3 text-sm font-medium text-[var(--mopo-text-secondary)] transition-colors hover:text-[var(--mopo-primary)]"
              >
                Sign in
              </Link>
            )}

            <button
              onClick={() => setMenuOpen(!menuOpen)}
              aria-label={menuOpen ? "Close menu" : "Open menu"}
              aria-expanded={menuOpen}
              className="md:hidden p-2 text-[var(--mopo-muted)] hover:text-white"
            >
              {menuOpen ? <X className="h-5 w-5" /> : <Menu className="h-5 w-5" />}
            </button>
          </div>
        </div>

        {/* Mobile menu */}
        {menuOpen && (
          <nav className="md:hidden border-t border-[var(--mopo-border)] px-4 py-3 space-y-1" aria-label="Mobile">
            {/* Mobile search — the hamburger menu had no search at all,
                and the header search icon only reveals the desktop input.
                Full-width form, same submit as desktop. */}
            <form onSubmit={submitSearch} role="search" className="relative pb-2">
              <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-[var(--mopo-muted)]" />
              <input
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                placeholder="Search movies..."
                aria-label="Search movies"
                className="h-10 w-full rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] pl-9 pr-3 text-sm text-[var(--mopo-text-primary)] placeholder:text-[var(--mopo-muted)] focus:border-[var(--mopo-primary)] focus:outline-none focus:ring-1 focus:ring-[var(--mopo-primary)]"
              />
            </form>
            {/* Mobile sign-in entry: the B2C hamburger menu had no
                sign-in link at all — fans on phones could not reach
                /auth/login from any B2C page. First item in the menu,
                gated on hydration (N5). */}
            {hydrated && !user && (
              <Link
                href="/auth/login"
                onClick={() => setMenuOpen(false)}
                className="flex items-center gap-3 rounded-lg bg-[var(--mopo-primary)]/20 px-3 py-2.5 text-sm font-medium text-[var(--mopo-primary)]"
              >
                <LogIn className="h-5 w-5" />
                Sign in
              </Link>
            )}
            {navLinks.map((link) => {
              const submenu = getSubmenu(link.label);
              return (
                <div key={link.label}>
                  <Link
                    href={link.href}
                    onClick={() => !submenu && setMenuOpen(false)}
                    className={cn(
                      "flex items-center gap-3 rounded-lg px-3 py-2.5 text-sm font-medium",
                      (submenu ? isGroupActive(link.label) : isActive(link.href))
                        ? "bg-[var(--mopo-primary)]/20 text-[var(--mopo-primary)]"
                        : "text-[var(--mopo-text-secondary)]"
                    )}
                  >
                    <link.icon className="h-5 w-5" />
                    {link.label}
                    {link.description && (
                      <span className="text-xs text-[var(--mopo-muted)] ml-auto hidden sm:inline">{link.description}</span>
                    )}
                  </Link>
                  {submenu && (
                    <div className="ml-6 mt-1 space-y-1 border-l border-[var(--mopo-primary)]/30 pl-3">
                      {submenu.map((sub) => (
                        <Link
                          key={sub.href}
                          href={sub.href}
                          onClick={() => setMenuOpen(false)}
                          className={cn(
                            "flex items-center gap-3 rounded-lg px-3 py-2 text-sm font-medium",
                            isActive(sub.href)
                              ? "bg-[var(--mopo-primary)]/20 text-[var(--mopo-primary)]"
                              : "text-[var(--mopo-text-secondary)]"
                          )}
                        >
                          <sub.icon className="h-4 w-4" />
                          {sub.label}
                        </Link>
                      ))}
                    </div>
                  )}
                </div>
              );
            })}
          </nav>
        )}
      </header>

      {/* Mobile bottom tabs */}
      <nav className="fixed bottom-0 left-0 right-0 z-40 flex md:hidden border-t border-[var(--mopo-border)] bg-[var(--mopo-navbar-start)] backdrop-blur-xl">
        {mobileTabLinks.map((link) => (
          <Link
            key={link.href}
            href={link.href}
            className={cn(
              "flex flex-1 flex-col items-center gap-0.5 py-2 text-[10px] font-medium transition-colors",
              isActive(link.href)
                ? "text-[var(--mopo-primary)]"
                : "text-[var(--mopo-muted)]"
            )}
          >
            <link.icon className="h-5 w-5" />
            {link.label}
          </Link>
        ))}
      </nav>
    </>
  );
}
