"use client";

import { useQuery } from "@tanstack/react-query";
import { motion } from "framer-motion";
import Link from "next/link";
import {
  Eye, DollarSign, Megaphone, ShieldAlert, Sparkles,
  TrendingUp, ArrowRight, AlertTriangle, Film, Clock,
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

  const { data, isLoading } = useQuery({
    queryKey: ["b2b-dashboard"],
    queryFn: () => api.get<ApiResponse<any>>("/api/v1/analytics/dashboard"),
  });

  const dashboard = data?.data;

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

      {/* KPI Cards */}
      {isLoading ? (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          {Array.from({ length: 4 }).map((_, i) => (
            <Skeleton key={i} className="h-40 rounded-[var(--radius-lg)]" />
          ))}
        </div>
      ) : (
        <motion.div variants={item} className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <StatCard
            icon={Eye}
            label="Total Views"
            value={dashboard?.totalViews?.toLocaleString() ?? "0"}
            trend={{ value: dashboard?.viewsTrend ?? 12, label: "vs last month" }}
            iconColor="#3b82f6"
          />
          <StatCard
            icon={DollarSign}
            label="Revenue"
            value={`$${(dashboard?.revenue ?? 0).toLocaleString()}`}
            trend={{ value: dashboard?.revenueTrend ?? 8, label: "vs last month" }}
            iconColor="#10b981"
          />
          <StatCard
            icon={Megaphone}
            label="Active Promotions"
            value={dashboard?.activePromotions ?? 0}
            trend={{ value: dashboard?.promotionsTrend ?? 5, label: "vs last month" }}
            iconColor="var(--mopo-accent)"
          />
          <StatCard
            icon={ShieldAlert}
            label="Piracy Alerts"
            value={dashboard?.piracyAlerts ?? 0}
            trend={{ value: dashboard?.piracyTrend ?? -3, label: "vs last month" }}
            iconColor="#ef4444"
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

      {/* Bottom Row: Recent Campaigns + Piracy Alerts */}
      <div className="grid gap-6 lg:grid-cols-2">
        {/* Recent Campaigns */}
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
              {isLoading ? (
                <div className="space-y-3">
                  {Array.from({ length: 3 }).map((_, i) => <Skeleton key={i} className="h-12" />)}
                </div>
              ) : (
                <div className="space-y-3">
                  {(dashboard?.recentCampaigns ?? []).length === 0 && (
                    <p className="text-sm text-[var(--mopo-muted)] py-8 text-center">No campaigns yet</p>
                  )}
                  {(dashboard?.recentCampaigns ?? []).slice(0, 5).map((c: any, i: number) => (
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

        {/* Recent Piracy Alerts */}
        <motion.div variants={item}>
          <Card>
            <CardHeader className="flex-row items-center justify-between">
              <CardTitle className="flex items-center gap-2">
                <ShieldAlert className="h-5 w-5 text-red-400" />
                Piracy Alerts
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
              ) : (
                <div className="space-y-3">
                  {(dashboard?.recentPiracyAlerts ?? []).length === 0 && (
                    <p className="text-sm text-[var(--mopo-muted)] py-8 text-center">No piracy alerts</p>
                  )}
                  {(dashboard?.recentPiracyAlerts ?? []).slice(0, 5).map((a: any, i: number) => (
                    <div key={a.id ?? i} className="flex items-center gap-3 rounded-lg border border-[var(--mopo-border)]/50 p-3">
                      <AlertTriangle
                        className="h-5 w-5 shrink-0"
                        style={{
                          color: a.severity === "HIGH" ? "#ef4444" : a.severity === "MEDIUM" ? "#f59e0b" : "#6b7280",
                        }}
                      />
                      <div className="flex-1 min-w-0">
                        <p className="text-sm font-medium text-[var(--mopo-text-primary)] truncate">{a.website ?? a.source}</p>
                        <p className="text-xs text-[var(--mopo-muted)]">{a.type ?? "Unauthorized stream"}</p>
                      </div>
                      <Badge variant={a.severity === "HIGH" ? "danger" : a.severity === "MEDIUM" ? "warning" : "secondary"}>
                        {a.severity}
                      </Badge>
                      <div className="flex items-center gap-1 text-xs text-[var(--mopo-muted)]">
                        <Clock className="h-3 w-3" />
                        {a.detectedAt ?? "Recently"}
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </CardContent>
          </Card>
        </motion.div>
      </div>
    </motion.div>
  );
}
