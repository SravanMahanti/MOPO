"use client";

import { useState } from "react";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { motion, AnimatePresence } from "framer-motion";
import {
  LayoutDashboard, BarChart3, Film, Scissors, DollarSign,
  Trophy, Megaphone, CreditCard, ChevronLeft, ChevronRight,
  Menu, X, TrendingUp, Shield, MessageSquare, LogOut, Search
} from "lucide-react";
import { cn } from "@/lib/utils";
import { ThemeSwitcher } from "./theme-switcher";
import { Avatar } from "./ui/avatar";
import { useAuthStore } from "@/stores/auth-store";

const navItems = [
  { label: "Dashboard", href: "/b2b/dashboard", icon: LayoutDashboard },
  {
    label: "Analytics", icon: BarChart3, children: [
      { label: "Overview", href: "/b2b/analytics", icon: BarChart3 },
      { label: "Box Office", href: "/b2b/analytics/box-office", icon: TrendingUp },
      { label: "Piracy", href: "/b2b/analytics/piracy", icon: Shield },
      { label: "Movie Talk", href: "/b2b/analytics/movie-talk", icon: MessageSquare },
      { label: "Movie Search", href: "/b2b/analytics/movies", icon: Search },
    ],
  },
  { label: "Supercuts", href: "/b2b/supercuts", icon: Scissors },
  { label: "Valuation", href: "/b2b/valuation", icon: DollarSign },
  { label: "Campaigns", href: "/b2b/campaigns", icon: Trophy },
  { label: "Promotions", href: "/b2b/promotions", icon: Megaphone },
  { label: "Billing", href: "/b2b/billing", icon: CreditCard },
];

type NavChild = { label: string; href: string; icon: React.ComponentType<{ className?: string }> };
type NavItem = { label: string; icon: React.ComponentType<{ className?: string }> } & (
  | { href: string; children?: never }
  | { href?: never; children: NavChild[] }
);

export function B2BSidebar() {
  const [collapsed, setCollapsed] = useState(false);
  const [mobileOpen, setMobileOpen] = useState(false);
  const [expandedGroup, setExpandedGroup] = useState<string | null>(null);
  const pathname = usePathname();
  const { user, clearAuth } = useAuthStore();

  const isActive = (href: string) => pathname === href || pathname.startsWith(href + "/");

  const renderNavItem = (item: NavItem, depth = 0) => {
    const Icon = item.icon;
    if (item.children) {
      const isExpanded = expandedGroup === item.label;
      const isChildActive = item.children.some((c) => isActive(c.href));
      return (
        <div key={item.label}>
          <button
            onClick={() => setExpandedGroup(isExpanded ? null : item.label)}
            className={cn(
              "flex w-full items-center gap-3 rounded-lg px-3 py-2.5 text-sm font-medium transition-colors",
              isChildActive ? "text-white bg-[var(--mopo-primary)]/20" : "text-[var(--mopo-text-secondary)] hover:text-[var(--mopo-text-primary)] hover:bg-white/5"
            )}
          >
            <Icon className="h-5 w-5 shrink-0" />
            {!collapsed && <span className="flex-1 text-left">{item.label}</span>}
            {!collapsed && <ChevronRight className={cn("h-4 w-4 transition-transform", isExpanded && "rotate-90")} />}
          </button>
          {!collapsed && isExpanded && (
            <div className="ml-4 mt-1 space-y-1 border-l border-[var(--mopo-border)] pl-3">
              {item.children.map((child) => renderNavItem(child as NavItem, depth + 1))}
            </div>
          )}
        </div>
      );
    }

    const href = item.href ?? "#";
    return (
      <Link
        key={href}
        href={href}
        onClick={() => setMobileOpen(false)}
        className={cn(
          "flex items-center gap-3 rounded-lg px-3 py-2.5 text-sm font-medium transition-all",
          isActive(href)
            ? "bg-gradient-to-r from-[var(--mopo-primary)]/20 to-transparent text-white border-l-[3px] border-[var(--mopo-primary)]"
            : "text-[var(--mopo-text-secondary)] hover:text-[var(--mopo-text-primary)] hover:bg-white/5"
        )}
        title={collapsed ? item.label : undefined}
      >
        <Icon className="h-5 w-5 shrink-0" />
        {!collapsed && <span>{item.label}</span>}
      </Link>
    );
  };

  const sidebarContent = (
    <div className="flex h-full flex-col">
      <div className="flex items-center gap-3 px-4 py-5 border-b border-[var(--mopo-border)]">
        <Film className="h-8 w-8 text-[var(--mopo-primary)] shrink-0" />
        {!collapsed && (
          <span className="text-xl font-extrabold tracking-tight text-[var(--mopo-text-primary)]">
            MO<span className="text-[var(--mopo-primary)]">PO</span>
          </span>
        )}
      </div>
      <nav className="flex-1 space-y-1 overflow-y-auto px-3 py-4">
        {(navItems as NavItem[]).map((item) => renderNavItem(item))}
      </nav>
      <div className="border-t border-[var(--mopo-border)] p-3 space-y-3">
        <ThemeSwitcher />
        {user && (
          <div className="flex items-center gap-3 rounded-lg px-2 py-2">
            <Avatar name={user.name} size="sm" />
            {!collapsed && (
              <div className="flex-1 min-w-0">
                <p className="text-sm font-medium text-[var(--mopo-text-primary)] truncate">{user.name}</p>
                <p className="text-xs text-[var(--mopo-muted)] truncate">{user.companyName || "Studio"}</p>
              </div>
            )}
            <button onClick={clearAuth} className="text-[var(--mopo-muted)] hover:text-red-400 transition-colors" title="Logout">
              <LogOut className="h-4 w-4" />
            </button>
          </div>
        )}
      </div>
    </div>
  );

  return (
    <>
      {/* Mobile hamburger */}
      <button
        onClick={() => setMobileOpen(true)}
        className="fixed top-4 left-4 z-50 rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-navbar-start)] p-2 text-[var(--mopo-text-primary)] md:hidden"
      >
        <Menu className="h-5 w-5" />
      </button>

      {/* Mobile overlay */}
      <AnimatePresence>
        {mobileOpen && (
          <>
            <motion.div
              initial={{ opacity: 0 }}
              animate={{ opacity: 1 }}
              exit={{ opacity: 0 }}
              onClick={() => setMobileOpen(false)}
              className="fixed inset-0 z-40 bg-black/60 md:hidden"
            />
            <motion.aside
              initial={{ x: -280 }}
              animate={{ x: 0 }}
              exit={{ x: -280 }}
              transition={{ type: "spring", damping: 25, stiffness: 300 }}
              className="fixed inset-y-0 left-0 z-50 w-[280px] bg-gradient-to-b from-[var(--mopo-navbar-start)] to-[var(--mopo-bg-end)] border-r border-[var(--mopo-border)] md:hidden"
            >
              <button
                onClick={() => setMobileOpen(false)}
                className="absolute top-4 right-4 text-[var(--mopo-muted)] hover:text-white"
              >
                <X className="h-5 w-5" />
              </button>
              {sidebarContent}
            </motion.aside>
          </>
        )}
      </AnimatePresence>

      {/* Desktop sidebar */}
      <aside
        className={cn(
          "hidden md:flex h-screen flex-col border-r border-[var(--mopo-border)] bg-gradient-to-b from-[var(--mopo-navbar-start)]/80 to-[var(--mopo-bg-end)] backdrop-blur-xl transition-all duration-300 sticky top-0",
          collapsed ? "w-[72px]" : "w-[260px]"
        )}
      >
        {sidebarContent}
        <button
          onClick={() => setCollapsed(!collapsed)}
          className="absolute -right-3 top-20 flex h-6 w-6 items-center justify-center rounded-full border border-[var(--mopo-border)] bg-[var(--mopo-navbar-start)] text-[var(--mopo-muted)] hover:text-white transition-colors"
        >
          {collapsed ? <ChevronRight className="h-3 w-3" /> : <ChevronLeft className="h-3 w-3" />}
        </button>
      </aside>
    </>
  );
}
