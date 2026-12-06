"use client";

import { useQuery } from "@tanstack/react-query";
import { motion } from "framer-motion";
import Link from "next/link";
import {
  Eye, DollarSign, Megaphone, ShieldAlert, Sparkles,
  TrendingUp, ArrowRight, AlertTriangle, Film,
  Scissors, Brain, Calendar, Dna, FileText, ShieldCheck,
  MessageSquare, BarChart3,
} from "lucide-react";
import { api } from "@/lib/api";
import type { ApiResponse } from "@/lib/types";
import { useAuthStore } from "@/stores/auth-store";
import { StatCard } from "@/components/ui/stat-card";
import { Card, CardHeader, CardTitle, CardContent } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Skeleton } from "@/components/ui/skeleton";

const container = { hidden: { opacity: 0 }, show: { opacity: 1, transition: { staggerChildren: 0.06 } } };
const item = { hidden: { opacity: 0, y: 20 }, show: { opacity: 1, y: 0 } };

const aiTools = [
  { label: "Smart Clips", href: "/b2b/supercuts", icon: Scissors, color: "var(--mopo-primary)", desc: "AI video creation" },
  { label: "Piracy Detection", href: "/b2b/analytics/piracy", icon: ShieldAlert, color: "#ef4444", desc: "Threat scanning" },
  { label: "Valuation", href: "/b2b/valuation", icon: DollarSign, color: "#10b981", desc: "Deal analysis" },
  { label: "Movie Talk", href: "/b2b/analytics/movie-talk", icon: MessageSquare, color: "#8b5cf6", desc: "Sentiment AI" },
  { label: "Release Timing", href: "/b2b/ai/release-timing", icon: Calendar, color: "#f59e0b", desc: "Optimal windows" },
  { label: "Audience DNA", href: "/b2b/ai/audience-dna", icon: Dna, color: "#06b6d4", desc: "Psychographics" },
  { label: "Marketing Brief", href: "/b2b/ai/marketing-brief", icon: FileText, color: "#ec4899", desc: "AI strategy" },
  { label: "Piracy Shield", href: "/b2b/ai/piracy-shield", icon: ShieldCheck, color: "#f97316", desc: "Pre-release risk" },
  { label: "Rights Clearance", href: "/b2b/ai/rights-clearance", icon: Brain, color: "#14b8a6", desc: "IP verification" },
];

export default function DashboardPage() {
  const { user } = useAuthStore();

  const { data, isLoading, isError, error } = useQuery({
    queryKey: ["b2b-dashboard"],
    queryFn: () => api.get<ApiResponse<any>>("/api/v1/analytics/dashboard"),
  });

  // Real campaigns list — the dashboard endpoint has no recentCampaigns
  // field, so the panel below reads the studio's own campaign list.
  // BR-12/N2: GET /api/v1/b2b/campaigns returns data: { campaigns, stats }
  // (an OBJECT, not an array). Reading data as an array and calling
  // .slice on it threw "recentCampaigns.slice is not a function" and
  // crashed the whole dashboard for every studio — worse than the old
  // $0s it replaced. Unwrap the campaigns key with an array guard.
  const { data: campaignsData, isLoading: campaignsLoading } = useQuery({
    queryKey: ["b2b-campaigns"],
    queryFn: () => api.get<ApiResponse<{ campaigns?: unknown[] }>>("/api/v1/b2b/campaigns"),
  });

  const dashboard = data?.data;
  // The backend dashboard returns ONLY totalViews, totalPromotions,
  // engagementRate, movieCount (+ selectedMovieId, boxOfficeAnalytics,
  // piracyStats, movieTalkSummary). There is no revenue, no per-period
  // trend, and no activePromotions/piracyAlerts count — so no revenue
  // card, no trend percentages, and no invented numbers anywhere below.
  const piracyStats = dashboard?.piracyStats as
    | { totalReports?: number; activeReports?: number }
    | undefined;
  const recentCampaigns: any[] = Array.isArray(campaignsData?.data?.campaigns)
    ? campaignsData.data.campaigns
    : [];

  return (
    <motion.div variants={container} initial="hidden" animate="show" className="space-y-8">
      {/* Header */}
      <motion.div variants={item} className="flex items-start justify-between">
        <div>
          <h1 className="text-3xl font-extrabold tracking-tight">
            Welcome back, <span className="text-[var(--mopo-primary)]">{user?.name ?? "Studio"}</span>
          </h1>
          <p className="mt-1 text-[var(--mopo-text-secondary)]">
            {user?.companyName ?? "Your studio"} command center &mdash; here&apos;s your overview.
          </p>
        </div>
        <Link href="/b2b/analytics">
          <Button variant="ghost" size="sm" className="gap-1.5">
            <BarChart3 className="h-4 w-4" /> Analytics <ArrowRight className="h-3 w-3" />
          </Button>
        </Link>
      </motion.div>

      {/* KPI Cards — real dashboard figures only, no trend percentages:
          the backend reports no per-period comparison. */}
      {isLoading ? (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          {Array.from({ length: 4 }).map((_, i) => (
            <Skeleton key={i} className="h-40 rounded-[var(--radius-lg)]" />
          ))}
        </div>
      ) : isError ? (
        <div className="rounded-[var(--radius-lg)] border border-red-500/30 bg-red-500/10 p-4">
          <p className="text-sm font-medium text-red-400">
            Dashboard figures couldn&apos;t be loaded: {(error as Error)?.message ?? "Unknown error"}
          </p>
          <p className="mt-1 text-xs text-[var(--mopo-muted)]">
            Analytics is a Pro feature — free studios see this instead of $0 figures.
          </p>
        </div>
      ) : (
        <motion.div variants={item} className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <StatCard
            icon={Eye}
            label="Total Views"
            value={dashboard?.totalViews?.toLocaleString() ?? "—"}
            iconColor="#3b82f6"
          />
          <StatCard
            icon={Megaphone}
            label="Total Promotions"
            value={dashboard?.totalPromotions?.toLocaleString() ?? "—"}
            iconColor="var(--mopo-accent)"
          />
          <StatCard
            icon={TrendingUp}
            label="Engagement Rate"
            value={dashboard?.engagementRate != null ? `${dashboard.engagementRate}%` : "—"}
            iconColor="#10b981"
          />
          <StatCard
            icon={Film}
            label="Movies Tracked"
            value={dashboard?.movieCount?.toLocaleString() ?? "—"}
            iconColor="#8b5cf6"
          />
        </motion.div>
      )}

      {/* AI Studio — replaces old Quick Actions that duplicated sidebar */}
      <motion.div variants={item}>
        <div className="flex items-center gap-2 mb-4">
          <Sparkles className="h-5 w-5 text-[var(--mopo-primary)]" />
          <h2 className="text-lg font-bold text-[var(--mopo-text-primary)]">AI Studio</h2>
          <span className="rounded-full bg-[var(--mopo-primary)]/15 px-2 py-0.5 text-[10px] font-bold text-[var(--mopo-primary)]">
            9 TOOLS
          </span>
        </div>
        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
          {aiTools.map((tool) => (
            <Link key={tool.href} href={tool.href}>
              <Card className="group flex cursor-pointer items-center gap-4 p-4 hover:border-[var(--mopo-primary)]/40 transition-all duration-200 hover:shadow-lg hover:shadow-[var(--mopo-primary)]/5">
                <div
                  className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl"
                  style={{ backgroundColor: `color-mix(in srgb, ${tool.color} 15%, transparent)` }}
                >
                  <tool.icon className="h-5 w-5" style={{ color: tool.color }} />
                </div>
                <div className="flex-1 min-w-0">
                  <span className="text-sm font-semibold text-[var(--mopo-text-primary)] group-hover:text-[var(--mopo-primary)] transition-colors">
                    {tool.label}
                  </span>
                  <p className="text-xs text-[var(--mopo-muted)] truncate">{tool.desc}</p>
                </div>
                <ArrowRight className="h-4 w-4 text-[var(--mopo-muted)] opacity-0 group-hover:opacity-100 transition-opacity" />
              </Card>
            </Link>
          ))}
        </div>
      </motion.div>

      {/* Bottom Row: Recent Campaigns + Piracy Reports */}
      <div className="grid gap-6 lg:grid-cols-2">
        {/* Recent Campaigns — real list from /api/v1/b2b/campaigns. */}
        <motion.div variants={item}>
          <Card>
            <CardHeader className="flex-row items-center justify-between">
              <CardTitle className="flex items-center gap-2">
                <Film className="h-5 w-5 text-[var(--mopo-primary)]" />
                Recent Campaigns
              </CardTitle>
              <Link href="/b2b/campaigns">
                <Button variant="ghost" size="sm">View All <ArrowRight className="ml-1 h-3 w-3" /></Button>
              </Link>
            </CardHeader>
            <CardContent>
              {campaignsLoading ? (
                <div className="space-y-3">
                  {Array.from({ length: 3 }).map((_, i) => <Skeleton key={i} className="h-12" />)}
                </div>
              ) : (
                <div className="space-y-3">
                  {recentCampaigns.length === 0 && (
                    <p className="text-sm text-[var(--mopo-muted)] py-8 text-center">No campaigns yet</p>
                  )}
                  {recentCampaigns.slice(0, 5).map((c: any, i: number) => (
                    <Link key={c.id ?? i} href={`/b2b/campaigns/${c.id}`} className="block">
                      <div className="flex items-center justify-between rounded-lg border border-[var(--mopo-border)]/50 p-3 transition-colors hover:bg-white/5">
                        <div>
                          <p className="text-sm font-medium text-[var(--mopo-text-primary)]">{c.title}</p>
                          <p className="text-xs text-[var(--mopo-muted)]">{c.movieTitle ?? "General"}</p>
                        </div>
                        <Badge variant={c.status === "ACTIVE" ? "success" : c.status === "ENDED" ? "secondary" : "warning"}>
                          {c.status}
                        </Badge>
                      </div>
                    </Link>
                  ))}
                </div>
              )}
            </CardContent>
          </Card>
        </motion.div>

        {/* Piracy Reports — real counts from dashboard.piracyStats for the
            selected (first tracked) movie. No per-alert list exists on the
            dashboard endpoint, so counts only — never invented rows. */}
        <motion.div variants={item}>
          <Card>
            <CardHeader className="flex-row items-center justify-between">
              <CardTitle className="flex items-center gap-2">
                <ShieldAlert className="h-5 w-5 text-red-400" />
                Piracy Reports
              </CardTitle>
              <Link href="/b2b/analytics/piracy">
                <Button variant="ghost" size="sm">View All <ArrowRight className="ml-1 h-3 w-3" /></Button>
              </Link>
            </CardHeader>
            <CardContent>
              {isLoading ? (
                <div className="space-y-3">
                  {Array.from({ length: 3 }).map((_, i) => <Skeleton key={i} className="h-12" />)}
                </div>
              ) : isError ? (
                <p className="text-sm text-[var(--mopo-muted)] py-8 text-center">
                  Piracy figures unavailable — dashboard failed to load.
                </p>
              ) : piracyStats == null ? (
                <p className="text-sm text-[var(--mopo-muted)] py-8 text-center">
                  No piracy data yet — track a movie to see reports here.
                </p>
              ) : (
                <div className="space-y-3">
                  <div className="flex items-center justify-between rounded-lg border border-[var(--mopo-border)]/50 p-3">
                    <div className="flex items-center gap-3">
                      <AlertTriangle className="h-5 w-5 shrink-0 text-red-400" />
                      <p className="text-sm font-medium text-[var(--mopo-text-primary)]">Active reports</p>
                    </div>
                    <span className="text-lg font-bold text-[var(--mopo-text-primary)]">
                      {piracyStats.activeReports ?? "—"}
                    </span>
                  </div>
                  <div className="flex items-center justify-between rounded-lg border border-[var(--mopo-border)]/50 p-3">
                    <div className="flex items-center gap-3">
                      <ShieldAlert className="h-5 w-5 shrink-0 text-[var(--mopo-muted)]" />
                      <p className="text-sm font-medium text-[var(--mopo-text-primary)]">Total reports</p>
                    </div>
                    <span className="text-lg font-bold text-[var(--mopo-text-primary)]">
                      {piracyStats.totalReports ?? "—"}
                    </span>
                  </div>
                  <p className="text-xs text-[var(--mopo-muted)]">
                    Reports for your first tracked movie. Open Piracy Detection for the full per-movie breakdown.
                  </p>
                </div>
              )}
            </CardContent>
          </Card>
        </motion.div>
      </div>
    </motion.div>
  );
}
