"use client";

import { useQuery } from "@tanstack/react-query";
import { motion } from "framer-motion";
import Link from "next/link";
import {
  TrendingUp, Shield, MessageSquare, Search, BarChart3,
  ArrowRight, Film, Eye, Megaphone, Sparkles,
} from "lucide-react";
import { api } from "@/lib/api";
import type { ApiResponse, Movie } from "@/lib/types";
import { Card, CardHeader, CardTitle, CardContent, CardDescription } from "@/components/ui/card";
import { StatCard } from "@/components/ui/stat-card";
import { Skeleton } from "@/components/ui/skeleton";

const container = { hidden: { opacity: 0 }, show: { opacity: 1, transition: { staggerChildren: 0.06 } } };
const item = { hidden: { opacity: 0, y: 20 }, show: { opacity: 1, y: 0 } };

const modules = [
  {
    title: "Box Office Analytics",
    description: "Track revenue, ticket sales, and occupancy rates across theaters and time periods.",
    href: "/b2b/analytics/box-office",
    icon: TrendingUp,
    color: "#10b981",
  },
  {
    title: "Piracy Detection",
    description: "AI-powered scanning to identify unauthorized distribution and streaming of your content.",
    href: "/b2b/analytics/piracy",
    icon: Shield,
    color: "#ef4444",
  },
  {
    title: "Movie Talk",
    description: "Monitor social sentiment, audience buzz, and engagement metrics across platforms.",
    href: "/b2b/analytics/movie-talk",
    icon: MessageSquare,
    color: "#8b5cf6",
  },
  {
    title: "Movie Search",
    description: "Search and import movies from TMDB to start tracking analytics and insights.",
    href: "/b2b/analytics/movies",
    icon: Search,
    color: "var(--mopo-accent)",
  },
];

export default function AnalyticsPage() {
  const { data, isLoading, isError, error } = useQuery({
    queryKey: ["analytics-overview"],
    queryFn: () => api.get<ApiResponse<any>>("/api/v1/analytics/dashboard"),
  });

  const { data: moviesData } = useQuery({
    queryKey: ["recent-movies"],
    queryFn: () => api.get<ApiResponse<Movie[]>>("/api/v1/analytics/movies/search", { params: { query: "" } }),
  });

  const stats = data?.data;

  return (
    <motion.div variants={container} initial="hidden" animate="show" className="space-y-8">
      <motion.div variants={item}>
        <h1 className="text-3xl font-extrabold tracking-tight">
          <BarChart3 className="mr-2 inline h-8 w-8 text-[var(--mopo-primary)]" />
          Analytics Hub
        </h1>
        <p className="mt-1 text-[var(--mopo-text-secondary)]">
          Comprehensive analytics and insights for your film portfolio.
        </p>
      </motion.div>

      {/* Summary Stats — real dashboard figures only. The backend has no
          revenue figure and no moviesTracked field (it is movieCount);
          unavailable figures show "—", never $0. */}
      {isLoading ? (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          {Array.from({ length: 4 }).map((_, i) => (
            <Skeleton key={i} className="h-36 rounded-[var(--radius-lg)]" />
          ))}
        </div>
      ) : isError ? (
        <div className="rounded-[var(--radius-lg)] border border-red-500/30 bg-red-500/10 p-4">
          <p className="text-sm font-medium text-red-400">
            Analytics figures couldn&apos;t be loaded: {(error as Error)?.message ?? "Unknown error"}
          </p>
          <p className="mt-1 text-xs text-[var(--mopo-muted)]">
            Analytics is a Pro feature — free studios see this instead of $0 figures.
          </p>
        </div>
      ) : (
        <motion.div variants={item} className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <StatCard icon={Eye} label="Total Views" value={stats?.totalViews?.toLocaleString() ?? "—"} iconColor="#3b82f6" />
          <StatCard icon={Megaphone} label="Total Promotions" value={stats?.totalPromotions?.toLocaleString() ?? "—"} iconColor="var(--mopo-accent)" />
          <StatCard icon={TrendingUp} label="Engagement Rate" value={stats?.engagementRate != null ? `${stats.engagementRate}%` : "—"} iconColor="#10b981" />
          <StatCard icon={Film} label="Movies Tracked" value={stats?.movieCount?.toLocaleString() ?? "—"} iconColor="var(--mopo-accent)" />
        </motion.div>
      )}

      {/* Analytics Modules */}
      <motion.div variants={item}>
        <div className="flex items-center gap-2 mb-6">
          <Sparkles className="h-5 w-5 text-[var(--mopo-primary)]" />
          <h2 className="text-lg font-bold text-[var(--mopo-text-primary)]">Analytics Modules</h2>
        </div>
        <div className="grid gap-4 sm:grid-cols-2">
          {modules.map((module) => (
            <Link key={module.href} href={module.href}>
              <Card className="group cursor-pointer p-6 hover:border-[var(--mopo-primary)]/40 transition-all duration-200 hover:shadow-lg hover:shadow-[var(--mopo-primary)]/5">
                <div className="flex items-start gap-4">
                  <div
                    className="flex h-12 w-12 shrink-0 items-center justify-center rounded-[var(--radius-md)]"
                    style={{ backgroundColor: `color-mix(in srgb, ${module.color} 15%, transparent)` }}
                  >
                    <module.icon className="h-6 w-6" style={{ color: module.color }} />
                  </div>
                  <div className="flex-1">
                    <h3 className="text-base font-bold text-[var(--mopo-text-primary)] group-hover:text-[var(--mopo-primary)] transition-colors">
                      {module.title}
                    </h3>
                    <p className="mt-1 text-sm text-[var(--mopo-text-secondary)]">{module.description}</p>
                  </div>
                  <ArrowRight className="h-5 w-5 text-[var(--mopo-muted)] opacity-0 group-hover:opacity-100 transition-opacity mt-1 shrink-0" />
                </div>
              </Card>
            </Link>
          ))}
        </div>
      </motion.div>

      {/* Recent Movies */}
      <motion.div variants={item}>
        <Card>
          <CardHeader>
            <CardTitle className="flex items-center gap-2">
              <Film className="h-5 w-5 text-[var(--mopo-primary)]" />
              Recent Movies
            </CardTitle>
            <CardDescription>Quick access to your tracked films</CardDescription>
          </CardHeader>
          <CardContent>
            {(moviesData?.data ?? []).length === 0 ? (
              <div className="py-12 text-center">
                <Film className="h-12 w-12 mx-auto mb-3 text-[var(--mopo-muted)] opacity-30" />
                <p className="text-sm text-[var(--mopo-muted)]">No movies imported yet</p>
                <Link href="/b2b/analytics/movies" className="text-[var(--mopo-primary)] hover:underline text-sm mt-2 inline-block">
                  Search &amp; import movies
                </Link>
              </div>
            ) : (
              <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
                {(moviesData?.data ?? []).slice(0, 6).map((movie: Movie) => (
                  <div
                    key={movie.id}
                    className="flex items-center gap-3 rounded-lg border border-[var(--mopo-border)]/50 p-3 transition-colors hover:border-[var(--mopo-primary)]/30 hover:bg-white/5"
                  >
                    {movie.posterUrl ? (
                      <img src={movie.posterUrl} alt={movie.title} className="h-14 w-10 rounded object-cover" />
                    ) : (
                      <div className="flex h-14 w-10 items-center justify-center rounded bg-[var(--mopo-input-bg)]">
                        <Film className="h-5 w-5 text-[var(--mopo-muted)]" />
                      </div>
                    )}
                    <div className="min-w-0 flex-1">
                      <p className="text-sm font-medium text-[var(--mopo-text-primary)] truncate">{movie.title}</p>
                      <p className="text-xs text-[var(--mopo-muted)]">{movie.genre ?? movie.releaseDate ?? ""}</p>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </CardContent>
        </Card>
      </motion.div>
    </motion.div>
  );
}
