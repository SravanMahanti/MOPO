"use client";

import { useQuery } from "@tanstack/react-query";
import { motion } from "framer-motion";
import {
  Flame, Star, Zap, TrendingUp, Heart, MessageCircle,
  Film, ChevronRight, BarChart3, Clock, Sparkles,
  Brain, Shield as ShieldIcon, HeartPulse,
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
    queryKey: ["gamification-stats", user?.id],
    queryFn: () => api.get<ApiResponse<GamificationStats>>("/api/v1/gamification/stats"),
    enabled: !!user,
  });

  const { data: recommended, isLoading: moviesLoading } = useQuery({
    queryKey: ["recommended-movies"],
    queryFn: () =>
      api.get<ApiResponse<PagedResponse<Movie>>>("/api/v1/movies", {
        params: { page: 0, size: 20, sort: "popular" },
      }),
  });

  const { data: activityData, isLoading: activityLoading } = useQuery({
    queryKey: ["activity-feed", user?.id],
    queryFn: () => api.get<ApiResponse<ActivityItem[]>>("/api/v1/social/feed"),
    enabled: !!user,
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
  const pollsPayload = pollsData?.data;
  const polls = Array.isArray(pollsPayload)
    ? pollsPayload
    : pollsPayload && typeof pollsPayload === "object" && "items" in pollsPayload
      ? (pollsPayload as { items: Poll[] }).items
      : [];

  return (
    <motion.div variants={container} initial="hidden" animate="show" className="space-y-8">
      {/* Welcome Banner */}
      <motion.div variants={item}>
        <div className="relative overflow-hidden rounded-[var(--radius-xl)] border border-[var(--mopo-border)]">
          <div className="absolute inset-0 bg-gradient-to-r from-[var(--mopo-primary)]/15 via-[var(--mopo-accent)]/5 to-transparent" />
          <div className="absolute top-0 right-0 w-96 h-96 bg-[var(--mopo-primary)]/5 rounded-full blur-3xl -mr-32 -mt-32" />
          <div className="relative p-6 md:p-8">
            <div className="flex flex-col md:flex-row md:items-center md:justify-between gap-6">
              <div>
                <div className="flex items-center gap-2 mb-2">
                  <Sparkles className="h-5 w-5 text-[var(--mopo-accent)]" />
                  <span className="text-sm font-semibold text-[var(--mopo-accent)]">Welcome back</span>
                </div>
                <h1 className="text-3xl md:text-4xl font-extrabold tracking-tight">
                  {user?.name?.split(" ")[0] ?? "Cinephile"}
                </h1>
                <p className="mt-2 text-[var(--mopo-text-secondary)]">
                  Discover trending movies and connect with fellow film enthusiasts
                </p>
              </div>
              {statsLoading ? (
                <div className="flex gap-6">
                  {Array.from({ length: 3 }).map((_, i) => (
                    <Skeleton key={i} className="h-16 w-20" />
                  ))}
                </div>
              ) : (
                <div className="flex gap-4 md:gap-6">
                  <motion.div whileHover={{ scale: 1.05 }} className="text-center p-4 rounded-[var(--radius-lg)] bg-[var(--mopo-accent)]/10 border border-[var(--mopo-accent)]/20">
                    <div className="flex items-center justify-center gap-1 text-[var(--mopo-accent)] mb-1">
                      <Zap className="h-5 w-5" />
                      <span className="text-2xl font-extrabold">{gamification?.totalPoints ?? 0}</span>
                    </div>
                    <p className="text-xs font-medium text-[var(--mopo-text-secondary)]">Points</p>
                  </motion.div>
                  <motion.div whileHover={{ scale: 1.05 }} className="text-center p-4 rounded-[var(--radius-lg)] bg-[var(--mopo-primary)]/10 border border-[var(--mopo-primary)]/20">
                    <div className="flex items-center justify-center gap-1 text-[var(--mopo-primary)] mb-1">
                      <Star className="h-5 w-5 fill-current" />
                      <span className="text-2xl font-extrabold">{gamification?.fanLevel ?? "Newcomer"}</span>
                    </div>
                    <p className="text-xs font-medium text-[var(--mopo-text-secondary)]">Level</p>
                  </motion.div>
                  <motion.div whileHover={{ scale: 1.05 }} className="text-center p-4 rounded-[var(--radius-lg)] bg-emerald-500/10 border border-emerald-500/20">
                    <div className="flex items-center justify-center gap-1 text-emerald-400 mb-1">
                      <Flame className="h-5 w-5" />
                      <span className="text-2xl font-extrabold">{gamification?.loginStreak ?? 0}</span>
                    </div>
                    <p className="text-xs font-medium text-[var(--mopo-text-secondary)]">Streak</p>
                  </motion.div>
                </div>
              )}
            </div>
          </div>
        </div>
      </motion.div>

      {/* AI Studio Features */}
      <motion.div variants={item}>
        <div className="flex items-center justify-between mb-4">
          <h2 className="text-xl font-bold flex items-center gap-2">
            <Sparkles className="h-5 w-5 text-[var(--mopo-accent)]" />
            AI Studio
          </h2>
        </div>
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
          <Link href="/b2c/ai/mood-journey">
            <motion.div whileHover={{ scale: 1.03 }} className="relative overflow-hidden rounded-[var(--radius-xl)] border border-[var(--mopo-border)] p-5 hover:border-[var(--mopo-primary)]/50 transition-all group cursor-pointer">
              <div className="absolute inset-0 bg-gradient-to-br from-purple-500/10 to-pink-500/5" />
              <div className="relative">
                <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-purple-500/15 mb-3">
                  <Brain className="h-5 w-5 text-purple-400" />
                </div>
                <h3 className="font-bold text-[var(--mopo-text-primary)] group-hover:text-[var(--mopo-primary)] transition-colors">Mood Journey</h3>
                <p className="text-xs text-[var(--mopo-text-secondary)] mt-1">Tell us your mood, get a curated film sequence for your emotional journey</p>
              </div>
            </motion.div>
          </Link>
          <Link href="/b2c/ai/spoiler-shield">
            <motion.div whileHover={{ scale: 1.03 }} className="relative overflow-hidden rounded-[var(--radius-xl)] border border-[var(--mopo-border)] p-5 hover:border-[var(--mopo-primary)]/50 transition-all group cursor-pointer">
              <div className="absolute inset-0 bg-gradient-to-br from-red-500/10 to-orange-500/5" />
              <div className="relative">
                <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-red-500/15 mb-3">
                  <ShieldIcon className="h-5 w-5 text-red-400" />
                </div>
                <h3 className="font-bold text-[var(--mopo-text-primary)] group-hover:text-[var(--mopo-primary)] transition-colors">Spoiler Shield</h3>
                <p className="text-xs text-[var(--mopo-text-secondary)] mt-1">Check text for spoilers and get personalized AI reviews</p>
              </div>
            </motion.div>
          </Link>
          <Link href="/b2c/ai/scene-vibes">
            <motion.div whileHover={{ scale: 1.03 }} className="relative overflow-hidden rounded-[var(--radius-xl)] border border-[var(--mopo-border)] p-5 hover:border-[var(--mopo-primary)]/50 transition-all group cursor-pointer">
              <div className="absolute inset-0 bg-gradient-to-br from-pink-500/10 to-red-500/5" />
              <div className="relative">
                <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-pink-500/15 mb-3">
                  <HeartPulse className="h-5 w-5 text-pink-400" />
                </div>
                <h3 className="font-bold text-[var(--mopo-text-primary)] group-hover:text-[var(--mopo-primary)] transition-colors">Scene Vibes</h3>
                <p className="text-xs text-[var(--mopo-text-secondary)] mt-1">Record emotions during a film and see how they align with the director</p>
              </div>
            </motion.div>
          </Link>
        </div>
      </motion.div>

      {/* Recommended Movies Rail */}
      <motion.div variants={item}>
        <div className="flex items-center justify-between mb-4">
          <h2 className="text-xl font-bold flex items-center gap-2">
            <TrendingUp className="h-5 w-5 text-[var(--mopo-primary)]" />
            Recommended For You
          </h2>
          <Link href="/b2c/discover">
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
              <Link key={movie.id} href={`/b2c/movies/${movie.id}`} className="flex-shrink-0 w-[160px] group">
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
            <CardHeader className="border-b border-[var(--mopo-border)]">
              <CardTitle className="flex items-center gap-2">
                <TrendingUp className="h-5 w-5 text-[var(--mopo-primary)]" />
                Community Buzz
              </CardTitle>
            </CardHeader>
            <CardContent className="pt-6">
              {activityLoading ? (
                <FeedSkeleton />
              ) : activities.length === 0 ? (
                <div className="text-center py-12">
                  <MessageCircle className="h-12 w-12 text-[var(--mopo-muted)]/40 mx-auto mb-3" />
                  <p className="text-[var(--mopo-muted)]">No activity yet</p>
                  <p className="text-xs text-[var(--mopo-muted)] mt-1">Follow other fans to see their activity</p>
                </div>
              ) : (
                <div className="space-y-4">
                  {activities.slice(0, 10).map((activity, idx) => {
                    const Icon = activityIcons[activity.type] ?? Zap;
                    return (
                      <motion.div
                        key={activity.id}
                        initial={{ opacity: 0, x: -10 }}
                        animate={{ opacity: 1, x: 0 }}
                        transition={{ delay: idx * 0.03 }}
                        className="flex gap-3 items-start p-3 rounded-[var(--radius-md)] hover:bg-[var(--mopo-input-bg)]/50 transition-colors group"
                      >
                        <Avatar name={activity.userName} size="sm" />
                        <div className="flex-1 min-w-0">
                          <p className="text-sm">
                            <Link href="#" className="font-semibold hover:text-[var(--mopo-primary)] transition-colors">
                              {activity.userName}
                            </Link>
                            {" "}
                            <span className="text-[var(--mopo-text-secondary)]">{activity.message}</span>
                            {activity.movieTitle && (
                              <Link href="#" className="font-semibold text-[var(--mopo-accent)] hover:underline">
                                {" "}{activity.movieTitle}
                              </Link>
                            )}
                          </p>
                          <p className="text-xs text-[var(--mopo-muted)] mt-0.5">
                            {new Date(activity.createdAt).toLocaleDateString()}
                          </p>
                        </div>
                        <Icon className="h-4 w-4 mt-1 text-[var(--mopo-muted)] group-hover:text-[var(--mopo-primary)] transition-colors flex-shrink-0" />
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
            <CardHeader className="border-b border-[var(--mopo-border)]">
              <CardTitle className="flex items-center gap-2">
                <BarChart3 className="h-5 w-5 text-[var(--mopo-accent)]" />
                Trending
              </CardTitle>
            </CardHeader>
            <CardContent className="pt-6">
              {pollsLoading ? (
                <div className="space-y-4">
                  {Array.from({ length: 3 }).map((_, i) => (
                    <Skeleton key={i} className="h-20 w-full" />
                  ))}
                </div>
              ) : polls.length === 0 ? (
                <div className="text-center py-8">
                  <BarChart3 className="h-10 w-10 text-[var(--mopo-muted)]/40 mx-auto mb-2" />
                  <p className="text-sm text-[var(--mopo-muted)]">No polls yet</p>
                </div>
              ) : (
                <div className="space-y-3">
                  {polls.map((poll, idx) => (
                    <Link key={poll.id} href="/b2c/community">
                      <motion.div
                        initial={{ opacity: 0, y: 5 }}
                        animate={{ opacity: 1, y: 0 }}
                        transition={{ delay: idx * 0.05 }}
                        className="rounded-[var(--radius-lg)] border border-[var(--mopo-border)] p-4 hover:border-[var(--mopo-primary)]/40 hover:bg-[var(--mopo-input-bg)]/40 transition-all group cursor-pointer"
                      >
                        <p className="text-sm font-semibold line-clamp-2 group-hover:text-[var(--mopo-primary)] transition-colors">{poll.question}</p>
                        <div className="flex items-center gap-2 mt-3 text-xs text-[var(--mopo-muted)]">
                          <BarChart3 className="h-3.5 w-3.5" />
                          <span className="font-medium">{poll.totalVotes} votes</span>
                          {poll.movieTitle && (
                            <Badge variant="secondary" className="text-[10px] py-0.5 px-2 ml-auto">
                              {poll.movieTitle}
                            </Badge>
                          )}
                        </div>
                      </motion.div>
                    </Link>
                  ))}
                </div>
              )}
              <Link href="/b2c/community" className="block mt-4">
                <Button variant="outline" size="sm" className="w-full gap-1">
                  All Polls <ChevronRight className="h-4 w-4" />
                </Button>
              </Link>
            </CardContent>
          </Card>
        </motion.div>
      </div>
    </motion.div>
  );
}
