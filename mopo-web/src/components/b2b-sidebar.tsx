"use client";

import { useState } from "react";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { motion, AnimatePresence } from "framer-motion";
import {
  LayoutDashboard, BarChart3, Film, Scissors, DollarSign,
  Trophy, Megaphone, CreditCard, ChevronLeft, ChevronRight,
  Menu, X, TrendingUp, Shield, MessageSquare, LogOut, Search,
  Sparkles, Brain, Calendar, Dna, FileText, ShieldCheck,
  Settings, Zap, Eye, Lock, Activity, Heart, Link2
} from "lucide-react";
import { cn } from "@/lib/utils";
import { logout } from "@/lib/api";
import { B2BThemeToggle } from "./b2b-theme-toggle";
import { Avatar } from "./ui/avatar";
import { useAuthStore } from "@/stores/auth-store";

const navItems = [
  { label: "Mission Control", href: "/b2b/dashboard", icon: LayoutDashboard },
  {
    label: "Protect", icon: ShieldCheck, badge: "PRO", badgeColor: "red", children: [
      { label: "Protection Center", href: "/b2b/piracy-protection", icon: Shield, description: "Dashboard & overview" },
      { label: "Scan & Takedown", href: "/b2b/piracy-protection/scan", icon: Zap, description: "Detect & submit notices" },
      { label: "Takedown History", href: "/b2b/piracy-protection/takedowns", icon: FileText, description: "Track all notices" },
      { label: "Monitoring", href: "/b2b/piracy-protection/monitoring", icon: Eye, description: "Configure monitoring" },
      { label: "Authorization", href: "/b2b/piracy-protection/authorize", icon: Lock, description: "DMCA setup" },
      { label: "Piracy Detection", href: "/b2b/analytics/piracy", icon: Shield, description: "AI threat scanning" },
      { label: "Piracy Shield", href: "/b2b/ai/piracy-shield", icon: ShieldCheck, description: "Pre-release risk" },
    ],
  },
  {
    label: "Analyze", icon: Brain, badge: "AI", badgeColor: "primary", children: [
      { label: "Film Health Score", href: "/b2b/ai/health-score", icon: Activity, description: "Composite film health" },
      { label: "Box Office Prediction", href: "/b2b/ai/box-office", icon: Brain, description: "Revenue forecasting" },
      { label: "Audience DNA", href: "/b2b/ai/audience-dna", icon: Dna, description: "Psychographics" },
      { label: "Valuation", href: "/b2b/valuation", icon: DollarSign, description: "AI deal analysis" },
      { label: "Release Timing", href: "/b2b/ai/release-timing", icon: Calendar, description: "Optimal windows" },
      { label: "Rights Clearance", href: "/b2b/ai/rights-clearance", icon: Brain, description: "IP verification" },
      { label: "Smart Clips", href: "/b2b/supercuts", icon: Scissors, description: "AI video creation" },
    ],
  },
  {
    label: "Promote", icon: Megaphone, children: [
      { label: "Campaigns", href: "/b2b/campaigns", icon: Trophy, description: "Movie Lover engagement campaigns" },
      { label: "Promotions", href: "/b2b/promotions", icon: Megaphone, description: "Promotional campaigns" },
      { label: "Marketing Brief", href: "/b2b/ai/marketing-brief", icon: FileText, description: "AI strategy" },
      { label: "Studio Bridge", href: "/b2b/studio-bridge", icon: Link2, description: "Connect with Movie Lovers" },
    ],
  },
  {
    label: "Insights", icon: BarChart3, children: [
      { label: "Analytics Overview", href: "/b2b/analytics", icon: BarChart3, description: "Dashboard overview" },
      { label: "Box Office Data", href: "/b2b/analytics/box-office", icon: TrendingUp, description: "Historical data" },
      { label: "Movie Talk", href: "/b2b/analytics/movie-talk", icon: MessageSquare, description: "Sentiment AI" },
      { label: "Movie Search", href: "/b2b/analytics/movies", icon: Search, description: "Search database" },
    ],
  },
  { label: "Billing", href: "/b2b/billing", icon: CreditCard },
];

type NavChild = { label: string; href: string; icon: React.ComponentType<{ className?: string }>; description?: string };
type NavItem = { label: string; icon: React.ComponentType<{ className?: string }>; badge?: string; badgeColor?: string } & (
  | { href: string; children?: never }
  | { href?: never; children: NavChild[] }
);

export function B2BSidebar() {
  const [collapsed, setCollapsed] = useState(false);
  const [mobileOpen, setMobileOpen] = useState(false);
  const [expandedGroups, setExpandedGroups] = useState<Set<string>>(new Set(["Protect"]));
  const pathname = usePathname();
  const { user } = useAuthStore();

  const isActive = (href: string) => pathname === href || pathname.startsWith(href + "/");

  const toggleGroup = (label: string) => {
    setExpandedGroups((prev) => {
      const next = new Set(prev);
      if (next.has(label)) next.delete(label);
      else next.add(label);
      return next;
    });
  };

  const renderNavItem = (item: NavItem, depth = 0) => {
    const Icon = item.icon;
    if (item.children) {
      const isExpanded = expandedGroups.has(item.label);
      const isChildActive = item.children.some((c) => isActive(c.href));
      const isProtect = item.label === "Protect";
      const hasBadge = !!item.badge;

      return (
        <div key={item.label}>
          <button
            onClick={() => toggleGroup(item.label)}
            className={cn(
              "flex w-full items-center gap-3 rounded-lg px-3 py-2.5 text-sm font-medium transition-colors",
              isChildActive
                ? isProtect
                  ? "text-red-600 bg-red-100 dark:text-red-400 dark:bg-red-500/10"
                  : "text-[var(--mopo-primary)] bg-[var(--mopo-primary)]/10"
                : "text-[var(--mopo-text-secondary)] hover:text-[var(--mopo-text-primary)] hover:bg-[var(--mopo-primary)]/5"
            )}
          >
            <Icon className={cn("h-5 w-5 shrink-0", isChildActive && (isProtect ? "text-red-400" : "text-[var(--mopo-primary)]"))} />
            {!collapsed && (
              <>
                <span className="flex-1 text-left">{item.label}</span>
                {hasBadge && (
                  <span className={cn(
                    "mr-1 rounded-full px-1.5 py-0.5 text-[10px] font-bold",
                    item.badgeColor === "red"
                      ? "bg-red-100 text-red-600 dark:bg-red-500/20 dark:text-red-400"
                      : "bg-[var(--mopo-primary)]/20 text-[var(--mopo-primary)]"
                  )}>
                    {item.badge}
                  </span>
                )}
                <ChevronRight className={cn("h-4 w-4 transition-transform duration-200", isExpanded && "rotate-90")} />
              </>
            )}
          </button>
          <AnimatePresence initial={false}>
            {!collapsed && isExpanded && (
              <motion.div
                initial={{ height: 0, opacity: 0 }}
                animate={{ height: "auto", opacity: 1 }}
                exit={{ height: 0, opacity: 0 }}
                transition={{ duration: 0.2 }}
                className="overflow-hidden"
              >
                <div className={cn(
                  "ml-4 mt-1 space-y-0.5 border-l pl-3",
                  isProtect ? "border-red-500/30" : "border-[var(--mopo-primary)]/30"
                )}>
                  {item.children.map((child) => renderNavItem(child as NavItem, depth + 1))}
                </div>
              </motion.div>
            )}
          </AnimatePresence>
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
          "flex items-center gap-3 rounded-lg px-3 py-2 text-sm font-medium transition-all",
          isActive(href)
            ? "bg-gradient-to-r from-[var(--mopo-primary)]/20 to-transparent text-[var(--mopo-text-primary)] border-l-[3px] border-[var(--mopo-primary)] -ml-[3px] pl-[calc(0.75rem+3px)]"
            : "text-[var(--mopo-text-secondary)] hover:text-[var(--mopo-text-primary)] hover:bg-[var(--mopo-primary)]/5"
        )}
        title={collapsed ? item.label : undefined}
      >
        <Icon className="h-4.5 w-4.5 shrink-0" />
        {!collapsed && <span>{item.label}</span>}
      </Link>
    );
  };

  const sidebarContent = (
    <div className="flex h-full flex-col">
      {/* Brand */}
      <div className="flex items-center gap-3 px-4 py-5 border-b border-[var(--mopo-border)]">
        <div className="flex h-9 w-9 items-center justify-center rounded-lg bg-[var(--mopo-primary)]/20">
          <Film className="h-5 w-5 text-[var(--mopo-primary)] shrink-0" />
        </div>
        {!collapsed && (
          <div className="flex flex-col">
            <span className="text-xl font-extrabold tracking-tight text-[var(--mopo-text-primary)]">
              MO<span className="text-[var(--mopo-primary)]">PO</span>
            </span>
            <span className="text-[9px] font-medium text-[var(--mopo-muted)] -mt-0.5 tracking-wider uppercase">Film Intelligence OS</span>
          </div>
        )}
      </div>

      {/* Navigation */}
      <nav className="flex-1 space-y-1 overflow-y-auto px-3 py-4">
        {(navItems as NavItem[]).map((item) => renderNavItem(item))}
      </nav>

      {/* Footer */}
      <div className="border-t border-[var(--mopo-border)] p-3 space-y-3">
        <B2BThemeToggle />
        {user && (
          <div className="flex items-center gap-3 rounded-lg px-2 py-2">
            <Avatar name={user.name} size="sm" />
            {!collapsed && (
              <div className="flex-1 min-w-0">
                <p className="text-sm font-medium text-[var(--mopo-text-primary)] truncate">{user.name}</p>
                <p className="text-xs text-[var(--mopo-muted)] truncate">{user.companyName || "Studio"}</p>
              </div>
            )}
            <button onClick={() => void logout()} className="text-[var(--mopo-muted)] hover:text-red-400 transition-colors" title="Logout">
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
                className="absolute top-4 right-4 text-[var(--mopo-muted)] hover:text-[var(--mopo-text-primary)] transition-colors"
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
          collapsed ? "w-[72px]" : "w-[280px]"
        )}
      >
        {sidebarContent}
        <button
          onClick={() => setCollapsed(!collapsed)}
          className="absolute -right-3 top-20 flex h-6 w-6 items-center justify-center rounded-full border border-[var(--mopo-border)] bg-[var(--mopo-navbar-start)] text-[var(--mopo-muted)] hover:text-[var(--mopo-text-primary)] transition-colors"
        >
          {collapsed ? <ChevronRight className="h-3 w-3" /> : <ChevronLeft className="h-3 w-3" />}
        </button>
      </aside>
    </>
  );
}
