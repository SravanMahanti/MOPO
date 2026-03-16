"use client";

import { useQuery } from "@tanstack/react-query";
import { motion } from "framer-motion";
import {
  Flame, Star, Zap, TrendingUp, Heart, MessageCircle,
  Film, ChevronRight, BarChart3, Clock,
} from "lucide-react";
import Link from "next/link";
import { api } from "@/lib/api";
import type {
  ApiResponse, PagedResponse, Movie, Poll, GamificationStats,
} from "@/lib/types";
import { useAuthStore } from "@/stores/auth-store";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { Avatar } from "@/components/ui/avatar";

interface ActivityItem {
  id: number;
  type: string;
  message: string;
  userName: string;
  movieTitle?: string;
  createdAt: string;
}

const container = {
  hidden: { opacity: 0 },
  show: { opacity: 1, transition: { staggerChildren: 0.06 } },
};
const item = {
  hidden: { opacity: 0, y: 20 },
  show: { opacity: 1, y: 0, transition: { duration: 0.4 } },
};

function MovieRailSkeleton() {
  return (
    <div className="flex gap-4 overflow-hidden">
      {Array.from({ length: 6 }).map((_, i) => (
        <div key={i} className="flex-shrink-0 w-[160px]">
          <Skeleton className="h-[240px] w-full rounded-[var(--radius-lg)]" />
          <Skeleton className="mt-2 h-4 w-3/4" />
          <Skeleton className="mt-1 h-3 w-1/2" />
        </div>
      ))}
    </div>
  );
}

function FeedSkeleton() {
  return (
    <div className="space-y-4">
      {Array.from({ length: 4 }).map((_, i) => (
        <div key={i} className="flex gap-3">
          <Skeleton className="h-10 w-10 rounded-full" />
          <div className="flex-1 space-y-2">
            <Skeleton className="h-4 w-3/4" />
            <Skeleton className="h-3 w-1/2" />
          </div>
        </div>
      ))}
    </div>
  );
}

const activityIcons: Record<string, typeof Heart> = {
  FAVORITE: Heart,
  REVIEW: Star,
  WATCHLIST: Film,
  COMMENT: MessageCircle,
  FOLLOW: Zap,
};

export default function FeedPage() {
  const user = useAuthStore((s) => s.user);

  const { data: stats, isLoading: statsLoading } = useQuery({
    queryKey: ["gamification-stats"],
    queryFn: () => api.get<ApiResponse<GamificationStats>>("/api/v1/gamification/stats"),
  });

  const { data: recommended, isLoading: moviesLoading } = useQuery({
    queryKey: ["recommended-movies"],
    queryFn: () =>
      api.get<ApiResponse<PagedResponse<Movie>>>("/api/v1/movies", {
        params: { page: 0, size: 20, sort: "popularity" },
      }),
  });

  const { data: activityData, isLoading: activityLoading } = useQuery({
    queryKey: ["activity-feed"],
    queryFn: () => api.get<ApiResponse<ActivityItem[]>>("/api/v1/social/feed"),
  });

  const { data: pollsData, isLoading: pollsLoading } = useQuery({
    queryKey: ["trending-polls"],
    queryFn: () =>
      api.get<ApiResponse<PagedResponse<Poll>>>("/api/v1/community/polls", {
        params: { page: 0, size: 5 },
      }),
  });

  const gamification = stats?.data;
  const movies = recommended?.data?.items ?? [];
  const activities = activityData?.data ?? [];
  const polls = pollsData?.data?.items ?? [];

  return (
    <motion.div variants={container} initial="hidden" animate="show" className="space-y-8">
      {/* Welcome Banner */}
      <motion.div variants={item}>
        <Card className="overflow-hidden border-[var(--mopo-primary)]/20">
          <div className="relative p-6 md:p-8">
            <div className="absolute inset-0 bg-gradient-to-r from-[var(--mopo-primary)]/10 to-transparent" />
            <div className="relative flex flex-col md:flex-row md:items-center md:justify-between gap-4">
              <div>
                <h1 className="text-2xl md:text-3xl font-extrabold tracking-tight">
                  Welcome back, {user?.name?.split(" ")[0] ?? "Cinephile"}
                </h1>
                <p className="mt-1 text-[var(--mopo-text-secondary)]">
                  Here&apos;s what&apos;s happening in the MOPO universe
                </p>
              </div>
              {statsLoading ? (
                <div className="flex gap-6">
                  {Array.from({ length: 3 }).map((_, i) => (
                    <Skeleton key={i} className="h-16 w-20" />
                  ))}
                </div>
              ) : (
                <div className="flex gap-6">
                  <div className="text-center">
                    <div className="flex items-center justify-center gap-1 text-[var(--mopo-accent)]">
                      <Zap className="h-4 w-4" />
                      <span className="text-2xl font-extrabold">{gamification?.totalPoints ?? 0}</span>
                    </div>
                    <p className="text-xs text-[var(--mopo-muted)]">Points</p>
                  </div>
                  <div className="text-center">
                    <div className="flex items-center justify-center gap-1 text-[var(--mopo-primary)]">
                      <Star className="h-4 w-4" />
                      <span className="text-2xl font-extrabold">{gamification?.fanLevel ?? "Newcomer"}</span>
                    </div>
                    <p className="text-xs text-[var(--mopo-muted)]">Level</p>
                  </div>
                  <div className="text-center">
                    <div className="flex items-center justify-center gap-1 text-emerald-400">
                      <Flame className="h-4 w-4" />
                      <span className="text-2xl font-extrabold">{gamification?.loginStreak ?? 0}</span>
                    </div>
                    <p className="text-xs text-[var(--mopo-muted)]">Streak</p>
                  </div>
                </div>
              )}
            </div>
          </div>
        </Card>
      </motion.div>

      {/* Recommended Movies Rail */}
      <motion.div variants={item}>
        <div className="flex items-center justify-between mb-4">
          <h2 className="text-xl font-bold flex items-center gap-2">
            <TrendingUp className="h-5 w-5 text-[var(--mopo-primary)]" />
            Recommended For You
          </h2>
          <Link href="/discover">
            <Button variant="ghost" size="sm" className="gap-1">
              See All <ChevronRight className="h-4 w-4" />
            </Button>
          </Link>
        </div>
        {moviesLoading ? (
          <MovieRailSkeleton />
        ) : (
          <div className="flex gap-4 overflow-x-auto pb-4 scrollbar-thin">
            {movies.map((movie) => (
              <Link key={movie.id} href={`/movies/${movie.id}`} className="flex-shrink-0 w-[160px] group">
                <motion.div whileHover={{ scale: 1.05 }} transition={{ duration: 0.2 }}>
                  <div className="relative aspect-[2/3] rounded-[var(--radius-lg)] overflow-hidden bg-[var(--mopo-input-bg)]">
                    {movie.posterUrl ? (
                      <img
                        src={movie.posterUrl}
                        alt={movie.title}
                        className="h-full w-full object-cover transition-transform duration-300 group-hover:scale-110"
                      />
                    ) : (
                      <div className="flex h-full items-center justify-center">
                        <Film className="h-10 w-10 text-[var(--mopo-muted)]" />
                      </div>
                    )}
                    {movie.tmdbRating && (
                      <div className="absolute top-2 right-2">
                        <Badge variant="accent" className="text-[10px]">
                          <Star className="mr-0.5 h-3 w-3" /> {movie.tmdbRating.toFixed(1)}
                        </Badge>
                      </div>
                    )}
                  </div>
                  <p className="mt-2 text-sm font-semibold truncate">{movie.title}</p>
                  <p className="text-xs text-[var(--mopo-muted)]">
                    {movie.releaseDate?.slice(0, 4)} {movie.genre && `· ${movie.genre.split(",")[0]}`}
                  </p>
                </motion.div>
              </Link>
            ))}
          </div>
        )}
      </motion.div>

      {/* Activity Feed + Trending Polls */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        {/* Activity Feed */}
        <motion.div variants={item} className="lg:col-span-2">
          <Card>
            <CardHeader>
              <CardTitle className="flex items-center gap-2">
                <Clock className="h-5 w-5 text-[var(--mopo-primary)]" />
                Activity Feed
              </CardTitle>
            </CardHeader>
            <CardContent>
              {activityLoading ? (
                <FeedSkeleton />
              ) : activities.length === 0 ? (
                <p className="text-center py-8 text-[var(--mopo-muted)]">
                  Follow other fans to see their activity here!
                </p>
              ) : (
                <div className="space-y-4">
                  {activities.slice(0, 10).map((activity) => {
                    const Icon = activityIcons[activity.type] ?? Zap;
                    return (
                      <motion.div
                        key={activity.id}
                        initial={{ opacity: 0, x: -10 }}
                        animate={{ opacity: 1, x: 0 }}
                        className="flex gap-3 items-start group"
                      >
                        <Avatar name={activity.userName} size="sm" />
                        <div className="flex-1 min-w-0">
                          <p className="text-sm">
                            <span className="font-semibold">{activity.userName}</span>{" "}
                            <span className="text-[var(--mopo-text-secondary)]">{activity.message}</span>
                            {activity.movieTitle && (
                              <span className="font-semibold text-[var(--mopo-accent)]">
                                {" "}{activity.movieTitle}
                              </span>
                            )}
                          </p>
                          <p className="text-xs text-[var(--mopo-muted)] mt-0.5">
                            {new Date(activity.createdAt).toLocaleDateString()}
                          </p>
                        </div>
                        <Icon className="h-4 w-4 mt-1 text-[var(--mopo-muted)] group-hover:text-[var(--mopo-primary)] transition-colors" />
                      </motion.div>
                    );
                  })}
                </div>
              )}
            </CardContent>
          </Card>
        </motion.div>

        {/* Trending Polls */}
        <motion.div variants={item}>
          <Card>
            <CardHeader>
              <CardTitle className="flex items-center gap-2">
                <BarChart3 className="h-5 w-5 text-[var(--mopo-accent)]" />
                Trending Polls
              </CardTitle>
            </CardHeader>
            <CardContent>
              {pollsLoading ? (
                <div className="space-y-4">
                  {Array.from({ length: 3 }).map((_, i) => (
                    <Skeleton key={i} className="h-16 w-full" />
                  ))}
                </div>
              ) : polls.length === 0 ? (
                <p className="text-center py-8 text-[var(--mopo-muted)]">No polls yet</p>
              ) : (
                <div className="space-y-4">
                  {polls.map((poll) => (
                    <Link key={poll.id} href="/community" className="block">
                      <div className="rounded-[var(--radius-md)] border border-[var(--mopo-border)] p-3 hover:border-[var(--mopo-primary)]/40 transition-colors">
                        <p className="text-sm font-semibold line-clamp-2">{poll.question}</p>
                        <div className="flex items-center gap-2 mt-2 text-xs text-[var(--mopo-muted)]">
                          <BarChart3 className="h-3 w-3" />
                          <span>{poll.totalVotes} votes</span>
                          {poll.movieTitle && (
                            <Badge variant="secondary" className="text-[10px] py-0 px-1.5">
                              {poll.movieTitle}
                            </Badge>
                          )}
                        </div>
                      </div>
                    </Link>
                  ))}
                </div>
              )}
              <Link href="/community">
                <Button variant="ghost" size="sm" className="mt-4 w-full gap-1">
                  View All Polls <ChevronRight className="h-4 w-4" />
                </Button>
              </Link>
            </CardContent>
          </Card>
        </motion.div>
      </div>
    </motion.div>
  );
}
