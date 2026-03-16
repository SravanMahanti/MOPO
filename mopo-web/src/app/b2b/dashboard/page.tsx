"use client";

import { useQuery } from "@tanstack/react-query";
import { motion } from "framer-motion";
import Link from "next/link";
import {
  Eye, DollarSign, Megaphone, ShieldAlert, Scissors, Search,
  TrendingUp, ArrowRight, AlertTriangle, Film, Clock,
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

const quickActions = [
  { label: "Create Supercut", href: "/b2b/supercuts/create", icon: Scissors, color: "var(--mopo-primary)" },
  { label: "Run Piracy Scan", href: "/b2b/analytics/piracy", icon: ShieldAlert, color: "#ef4444" },
  { label: "Box Office Analytics", href: "/b2b/analytics/box-office", icon: TrendingUp, color: "#10b981" },
  { label: "Search Movies", href: "/b2b/analytics/movies", icon: Search, color: "var(--mopo-accent)" },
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
      <motion.div variants={item}>
        <h1 className="text-3xl font-extrabold tracking-tight">
          Welcome back, <span className="text-[var(--mopo-primary)]">{user?.name ?? "Studio"}</span>
        </h1>
        <p className="mt-1 text-[var(--mopo-text-secondary)]">
          {user?.companyName ?? "Your studio"} command center &mdash; here&apos;s your overview.
        </p>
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

      {/* Quick Actions */}
      <motion.div variants={item}>
        <h2 className="mb-4 text-lg font-bold text-[var(--mopo-text-primary)]">Quick Actions</h2>
        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
          {quickActions.map((action) => (
            <Link key={action.href} href={action.href}>
              <Card className="group flex cursor-pointer items-center gap-4 p-4 hover:border-[var(--mopo-primary)]/40">
                <div
                  className="flex h-11 w-11 shrink-0 items-center justify-center rounded-[var(--radius-md)]"
                  style={{ backgroundColor: `color-mix(in srgb, ${action.color} 15%, transparent)` }}
                >
                  <action.icon className="h-5 w-5" style={{ color: action.color }} />
                </div>
                <span className="text-sm font-semibold text-[var(--mopo-text-primary)] group-hover:text-[var(--mopo-primary)] transition-colors">
                  {action.label}
                </span>
                <ArrowRight className="ml-auto h-4 w-4 text-[var(--mopo-muted)] opacity-0 group-hover:opacity-100 transition-opacity" />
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
