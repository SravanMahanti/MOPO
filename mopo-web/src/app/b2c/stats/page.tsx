"use client";

import { useState, useEffect } from "react";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { motion } from "framer-motion";
import Link from "next/link";
import {
  Film, Clock, TrendingUp, Calendar, Search, Share2,
  Award, Zap, Download, ChevronRight
} from "lucide-react";
import { api } from "@/lib/api";
import { useAuthStore } from "@/stores/auth-store";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Skeleton } from "@/components/ui/skeleton";
import { Input } from "@/components/ui/input";
import { cn } from "@/lib/utils";

interface Stats {
  totalMoviesWatched: number;
  totalHoursWatched: number;
  currentStreak: number;
  favoriteGenre: string;
}

interface GenreBreakdown {
  genre: string;
  count: number;
  percentage: number;
}

interface TopDirector {
  name: string;
  movieCount: number;
  posterUrl?: string;
}

interface MonthlyActivity {
  month: string;
  count: number;
}

interface WatchStatsData {
  stats: Stats;
  genreBreakdown: GenreBreakdown[];
  topDirectors: TopDirector[];
  monthlyActivity: MonthlyActivity[];
}

const container = {
  hidden: { opacity: 0 },
  show: {
    opacity: 1,
    transition: { staggerChildren: 0.08 },
  },
};

const item = {
  hidden: { opacity: 0, y: 20 },
  show: { opacity: 1, y: 0 },
};

function AnimatedCounter({
  value,
  label,
  icon: Icon,
  unit = "",
}: {
  value: number | string;
  label: string;
  icon: React.ComponentType<{ className?: string }>;
  unit?: string;
}) {
  const [displayValue, setDisplayValue] = useState(0);

  useEffect(() => {
    if (typeof value === "string") return;

    const duration = 1000;
    const step = value / (duration / 16);
    let current = 0;

    const timer = setInterval(() => {
      current += step;
      if (current >= value) {
        setDisplayValue(value);
        clearInterval(timer);
      } else {
        setDisplayValue(Math.floor(current));
      }
    }, 16);

    return () => clearInterval(timer);
  }, [value]);

  const displayText = typeof value === "string" ? value : `${displayValue}${unit}`;

  return (
    <motion.div variants={item} className="text-center">
      <div className="inline-flex items-center justify-center h-16 w-16 rounded-full bg-gradient-to-br from-[var(--mopo-primary)]/20 to-[var(--mopo-accent)]/20 mb-3">
        <Icon className="h-8 w-8 text-[var(--mopo-primary)]" />
      </div>
      <p className="text-3xl md:text-4xl font-bold text-white">{displayText}</p>
      <p className="text-sm text-[var(--mopo-text-secondary)] mt-1">{label}</p>
    </motion.div>
  );
}

function GenreChart({ genres }: { genres: GenreBreakdown[] }) {
  const total = genres.reduce((sum, g) => sum + g.count, 0);
  const chartGenres = genres.slice(0, 5);
  const colors = [
    "from-blue-500 to-blue-600",
    "from-purple-500 to-purple-600",
    "from-pink-500 to-pink-600",
    "from-orange-500 to-orange-600",
    "from-green-500 to-green-600",
  ];

  return (
    <div className="space-y-4">
      {chartGenres.map((genre, idx) => (
        <motion.div key={genre.genre} variants={item}>
          <div className="flex items-center justify-between mb-2">
            <span className="text-sm font-medium text-[var(--mopo-text-primary)]">
              {genre.genre}
            </span>
            <span className="text-xs text-[var(--mopo-text-secondary)]">
              {genre.count} ({genre.percentage}%)
            </span>
          </div>
          <div className="w-full h-2 rounded-full bg-[var(--mopo-border)] overflow-hidden">
            <motion.div
              className={cn("h-full bg-gradient-to-r", colors[idx % colors.length])}
              initial={{ width: 0 }}
              animate={{ width: `${genre.percentage}%` }}
              transition={{ delay: 0.2 + idx * 0.1, duration: 0.8 }}
            />
          </div>
        </motion.div>
      ))}
    </div>
  );
}

function BarChart({ data }: { data: MonthlyActivity[] }) {
  const maxCount = Math.max(...data.map((d) => d.count), 1);

  return (
    <div className="flex items-end gap-1.5 h-32 justify-around">
      {data.slice(-6).map((month, idx) => (
        <motion.div
          key={month.month}
          initial={{ height: 0 }}
          animate={{ height: `${(month.count / maxCount) * 100}%` }}
          transition={{ delay: idx * 0.1, duration: 0.6 }}
          className="flex-1 bg-gradient-to-t from-[var(--mopo-primary)] to-[var(--mopo-accent)] rounded-t-lg hover:shadow-lg hover:shadow-[var(--mopo-primary)]/50 transition-all group relative"
          title={`${month.month}: ${month.count}`}
        >
          <span className="absolute -top-6 left-1/2 -translate-x-1/2 text-xs font-medium text-[var(--mopo-text-secondary)] group-hover:text-white opacity-0 group-hover:opacity-100 transition-opacity">
            {month.count}
          </span>
        </motion.div>
      ))}
    </div>
  );
}

export default function StatsPage() {
  const [searchOpen, setSearchOpen] = useState(false);
  const [selectedMovie, setSelectedMovie] = useState<string>("");
  const queryClient = useQueryClient();
  const user = useAuthStore((s) => s.user);

  const { data, isLoading } = useQuery({
    queryKey: ["watch-stats"],
    queryFn: () => api.get<WatchStatsData>("/api/v1/watch-stats/summary"),
  });

  const logMovieMutation = useMutation({
    mutationFn: (movieId: string) =>
      api.post(`/api/v1/watch-stats/log/${movieId}`, {}),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["watch-stats"] });
      setSearchOpen(false);
      setSelectedMovie("");
    },
  });

  const stats = data;

  if (isLoading) {
    return (
      <div className="space-y-8">
        <Skeleton className="h-32 w-full" />
        <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
          {[1, 2, 3, 4].map((i) => (
            <Skeleton key={i} className="h-64 w-full" />
          ))}
        </div>
      </div>
    );
  }

  // No error branch here before meant a failed fetch (e.g. an anonymous
  // visitor, since watch stats need an account) showed skeletons forever.
  if (!stats) {
    return (
      <div className="flex flex-col items-center justify-center py-24 text-center">
        <TrendingUp className="h-16 w-16 text-[var(--mopo-muted)] mb-4" />
        <h2 className="text-xl font-bold">Watch stats not available</h2>
        <p className="mt-2 text-[var(--mopo-text-secondary)]">
          {user
            ? "Your watch stats couldn't be loaded right now."
            : "Watch stats belong to an account — sign in to see yours."}
        </p>
        {!user && (
          <Link
            href="/auth/login"
            className="mt-4 inline-flex h-10 items-center rounded-full bg-[var(--mopo-primary)] px-5 text-sm font-semibold text-white"
          >
            Sign in
          </Link>
        )}
      </div>
    );
  }

  return (
    <motion.div
      initial={{ opacity: 0 }}
      animate={{ opacity: 1 }}
      className="space-y-8 pb-12"
    >
      {/* Header */}
      <div className="mb-8">
        <div className="flex items-center gap-3 mb-2">
          <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-gradient-to-br from-[var(--mopo-primary)]/20 to-[var(--mopo-accent)]/20">
            <TrendingUp className="h-6 w-6 text-[var(--mopo-primary)]" />
          </div>
          <h1 className="text-3xl font-bold text-white">Watch Stats</h1>
        </div>
        <p className="text-[var(--mopo-text-secondary)] ml-13">
          Track your movie-watching habits and discover your preferences
        </p>
      </div>

      {/* Hero Stats */}
      <motion.div
        variants={container}
        initial="hidden"
        animate="show"
        className="grid grid-cols-1 md:grid-cols-3 gap-6"
      >
        <AnimatedCounter
          value={stats.stats?.totalMoviesWatched ?? 0}
          label="Movies Watched"
          icon={Film}
        />
        <AnimatedCounter
          value={stats.stats?.totalHoursWatched ?? 0}
          label="Total Hours"
          icon={Clock}
          unit=""
        />
        <AnimatedCounter
          value={stats.stats?.currentStreak ?? 0}
          label="Day Streak"
          icon={Zap}
        />
      </motion.div>

      {/* Genre Breakdown & Top Directors */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        {/* Genre Breakdown */}
        <motion.div variants={item}>
          <Card className="border-[var(--mopo-border)] h-full">
            <CardHeader className="border-b border-[var(--mopo-border)]">
              <CardTitle className="flex items-center gap-2">
                <Award className="h-5 w-5 text-[var(--mopo-primary)]" />
                Genre Breakdown
              </CardTitle>
            </CardHeader>
            <CardContent className="pt-6">
              {stats.genreBreakdown && stats.genreBreakdown.length > 0 ? (
                <GenreChart genres={stats.genreBreakdown} />
              ) : (
                <div className="text-center py-8 text-[var(--mopo-text-secondary)]">
                  No genre data yet
                </div>
              )}
            </CardContent>
          </Card>
        </motion.div>

        {/* Top Directors */}
        <motion.div variants={item}>
          <Card className="border-[var(--mopo-border)] h-full">
            <CardHeader className="border-b border-[var(--mopo-border)]">
              <CardTitle className="flex items-center gap-2">
                <Film className="h-5 w-5 text-[var(--mopo-primary)]" />
                Top Directors
              </CardTitle>
            </CardHeader>
            <CardContent className="pt-6">
              {stats.topDirectors && stats.topDirectors.length > 0 ? (
                <div className="space-y-3">
                  {stats.topDirectors.slice(0, 5).map((director, idx) => (
                    <motion.div
                      key={director.name}
                      variants={item}
                      className="flex items-center gap-3 p-3 rounded-lg hover:bg-[var(--mopo-input-bg)]/50 transition-colors group"
                    >
                      <span className="text-sm font-bold text-[var(--mopo-primary)] w-6 text-center">
                        #{idx + 1}
                      </span>
                      <div className="flex-1 min-w-0">
                        <p className="text-sm font-semibold text-white truncate">
                          {director.name}
                        </p>
                        <p className="text-xs text-[var(--mopo-text-secondary)]">
                          {director.movieCount} movie{director.movieCount !== 1 ? "s" : ""}
                        </p>
                      </div>
                      <ChevronRight className="h-4 w-4 text-[var(--mopo-muted)] group-hover:text-[var(--mopo-primary)] transition-colors" />
                    </motion.div>
                  ))}
                </div>
              ) : (
                <div className="text-center py-8 text-[var(--mopo-text-secondary)]">
                  No director data yet
                </div>
              )}
            </CardContent>
          </Card>
        </motion.div>
      </div>

      {/* Monthly Activity */}
      <motion.div variants={item}>
        <Card className="border-[var(--mopo-border)]">
          <CardHeader className="border-b border-[var(--mopo-border)]">
            <CardTitle className="flex items-center gap-2">
              <Calendar className="h-5 w-5 text-[var(--mopo-primary)]" />
              Monthly Watch Activity
            </CardTitle>
          </CardHeader>
          <CardContent className="pt-8 pb-6">
            {stats.monthlyActivity && stats.monthlyActivity.length > 0 ? (
              <BarChart data={stats.monthlyActivity} />
            ) : (
              <div className="text-center py-12 text-[var(--mopo-text-secondary)]">
                No activity data yet
              </div>
            )}
          </CardContent>
        </Card>
      </motion.div>

      {/* Log Movie & Generate Wrapped */}
      <motion.div
        variants={container}
        initial="hidden"
        animate="show"
        className="grid grid-cols-1 md:grid-cols-2 gap-6"
      >
        {/* Log Movie Section */}
        <motion.div variants={item}>
          <Card className="border-[var(--mopo-border)] bg-gradient-to-br from-[var(--mopo-primary)]/5 to-[var(--mopo-accent)]/5">
            <CardHeader>
              <CardTitle className="flex items-center gap-2">
                <Film className="h-5 w-5" /> Log a Movie
              </CardTitle>
            </CardHeader>
            <CardContent className="space-y-4">
              <p className="text-sm text-[var(--mopo-text-secondary)]">
                Record a movie you watched to update your stats
              </p>
              {searchOpen ? (
                <div className="space-y-3">
                  <div className="relative">
                    <Search className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-[var(--mopo-muted)]" />
                    <Input
                      type="text"
                      placeholder="Search movies..."
                      value={selectedMovie}
                      onChange={(e) => setSelectedMovie(e.target.value)}
                      autoFocus
                      className="pl-9"
                    />
                  </div>
                  <div className="flex gap-2">
                    <Button
                      onClick={() => logMovieMutation.mutate(selectedMovie)}
                      disabled={!selectedMovie.trim() || logMovieMutation.isPending}
                      loading={logMovieMutation.isPending}
                      className="flex-1"
                    >
                      Log Movie
                    </Button>
                    <Button
                      onClick={() => setSearchOpen(false)}
                      variant="ghost"
                      className="flex-1"
                    >
                      Cancel
                    </Button>
                  </div>
                </div>
              ) : (
                <Button
                  onClick={() => setSearchOpen(true)}
                  className="w-full"
                  size="lg"
                >
                  <Search className="h-4 w-4 mr-2" />
                  Search & Log
                </Button>
              )}
            </CardContent>
          </Card>
        </motion.div>

        {/* Generate Wrapped */}
        <motion.div variants={item}>
          <Card className="border-[var(--mopo-border)] bg-gradient-to-br from-[var(--mopo-accent)]/5 to-[var(--mopo-primary)]/5">
            <CardHeader>
              <CardTitle className="flex items-center gap-2">
                <Award className="h-5 w-5" /> MOPO Wrapped
              </CardTitle>
            </CardHeader>
            <CardContent className="space-y-4">
              <p className="text-sm text-[var(--mopo-text-secondary)]">
                Generate a shareable summary of your year in movies
              </p>
              <Button
                className="w-full bg-gradient-to-r from-[var(--mopo-accent)] to-[var(--mopo-primary)] hover:from-[var(--mopo-accent)]/80 hover:to-[var(--mopo-primary)]/80"
                size="lg"
              >
                <Share2 className="h-4 w-4 mr-2" />
                Generate & Share
              </Button>
            </CardContent>
          </Card>
        </motion.div>
      </motion.div>
    </motion.div>
  );
}
