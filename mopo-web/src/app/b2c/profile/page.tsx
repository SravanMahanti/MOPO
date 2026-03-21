"use client";

import { useState } from "react";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { motion } from "framer-motion";
import {
  User, Edit3, Save, X, Zap, Star, Flame,
  Award, Film, Heart, MessageCircle, Clock,
} from "lucide-react";
import { api } from "@/lib/api";
import type { ApiResponse, GamificationStats } from "@/lib/types";
import { useAuthStore } from "@/stores/auth-store";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Input } from "@/components/ui/input";
import { Skeleton } from "@/components/ui/skeleton";
import { Avatar } from "@/components/ui/avatar";
import { StatCard } from "@/components/ui/stat-card";

const GENRE_OPTIONS = [
  "Action", "Drama", "Comedy", "Horror", "Sci-Fi",
  "Romance", "Thriller", "Animation", "Documentary", "Adventure",
  "Fantasy", "Mystery", "Musical", "Western",
];

interface ActivityItem {
  id: number;
  type: string;
  message: string;
  movieTitle?: string;
  createdAt: string;
}

const activityIcons: Record<string, typeof Heart> = {
  FAVORITE: Heart,
  REVIEW: Star,
  WATCHLIST: Film,
  COMMENT: MessageCircle,
};

export default function ProfilePage() {
  const queryClient = useQueryClient();
  const { user, setAuth } = useAuthStore();
  const [editing, setEditing] = useState(false);
  const [name, setName] = useState(user?.name ?? "");
  const [bio, setBio] = useState(user?.bio ?? "");
  const [favoriteGenres, setFavoriteGenres] = useState<string[]>(
    user?.favoriteGenres?.split(",").map((g) => g.trim()).filter(Boolean) ?? []
  );

  const { data: statsData, isLoading: statsLoading } = useQuery({
    queryKey: ["gamification-stats"],
    queryFn: () => api.get<ApiResponse<GamificationStats>>("/api/v1/gamification/stats"),
  });

  const { data: activityData, isLoading: activityLoading } = useQuery({
    queryKey: ["my-activity"],
    queryFn: () => api.get<ApiResponse<ActivityItem[]>>("/api/v1/social/my-activity"),
  });

  const updateMutation = useMutation({
    mutationFn: () =>
      api.put<ApiResponse<{ id: number; name: string; email: string; bio?: string; favoriteGenres?: string }>>(
        "/api/v1/users/profile",
        { name, bio, favoriteGenres: favoriteGenres.join(", ") }
      ),
    onSuccess: (res) => {
      if (user) {
        setAuth({ ...user, name: res.data.name, bio: res.data.bio, favoriteGenres: res.data.favoriteGenres }, useAuthStore.getState().token!);
      }
      setEditing(false);
      queryClient.invalidateQueries({ queryKey: ["user-profile"] });
    },
  });

  const gamification = statsData?.data;
  const activities = activityData?.data ?? [];

  const toggleGenre = (genre: string) => {
    setFavoriteGenres((prev) =>
      prev.includes(genre) ? prev.filter((g) => g !== genre) : [...prev, genre]
    );
  };

  return (
    <motion.div initial={{ opacity: 0 }} animate={{ opacity: 1 }} className="space-y-6">
      {/* Profile Header */}
      <Card className="overflow-hidden border border-[var(--mopo-border)]">
        <div className="relative h-40 bg-gradient-to-r from-[var(--mopo-primary)]/25 via-[var(--mopo-accent)]/15 to-transparent">
          <div className="absolute top-0 right-0 w-72 h-72 bg-[var(--mopo-primary)]/10 rounded-full blur-3xl -mr-32 -mt-24" />
        </div>
        <CardContent className="relative -mt-20 pb-6">
          <div className="flex flex-col sm:flex-row items-start sm:items-end gap-4 md:gap-6">
            <motion.div
              whileHover={{ scale: 1.05 }}
              className="rounded-full border-4 border-[var(--mopo-bg-start)] shadow-xl overflow-hidden"
            >
              <Avatar name={user?.name ?? "User"} size="lg" className="h-28 w-28 text-3xl" />
            </motion.div>
            <div className="flex-1 min-w-0 mt-2">
              {editing ? (
                <Input
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  className="text-2xl font-bold mb-2 max-w-xs"
                />
              ) : (
                <h1 className="text-3xl font-extrabold tracking-tight">{user?.name}</h1>
              )}
              <p className="text-sm text-[var(--mopo-text-secondary)]">{user?.email}</p>
            </div>
            <div className="flex gap-2 flex-shrink-0">
              {editing ? (
                <>
                  <Button
                    variant="ghost"
                    size="sm"
                    onClick={() => {
                      setEditing(false);
                      setName(user?.name ?? "");
                      setBio(user?.bio ?? "");
                      setFavoriteGenres(user?.favoriteGenres?.split(",").map((g) => g.trim()).filter(Boolean) ?? []);
                    }}
                    className="gap-1"
                  >
                    <X className="h-4 w-4" /> Cancel
                  </Button>
                  <Button
                    size="sm"
                    onClick={() => updateMutation.mutate()}
                    loading={updateMutation.isPending}
                    className="gap-1"
                  >
                    <Save className="h-4 w-4" /> Save
                  </Button>
                </>
              ) : (
                <Button variant="secondary" size="sm" onClick={() => setEditing(true)} className="gap-1">
                  <Edit3 className="h-4 w-4" /> Edit
                </Button>
              )}
            </div>
          </div>

          {/* Bio */}
          <div className="mt-4">
            {editing ? (
              <textarea
                placeholder="Tell us about yourself..."
                value={bio}
                onChange={(e) => setBio(e.target.value)}
                className="w-full rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] p-3 text-sm text-[var(--mopo-text-primary)] placeholder:text-[var(--mopo-muted)] focus:outline-none focus:ring-2 focus:ring-[var(--mopo-primary)]/20 min-h-[80px] resize-none"
              />
            ) : (
              <p className="text-sm text-[var(--mopo-text-secondary)]">
                {user?.bio || "No bio yet. Click edit to add one!"}
              </p>
            )}
          </div>

          {/* Favorite Genres */}
          <div className="mt-4">
            <h3 className="text-sm font-semibold mb-2 text-[var(--mopo-muted)]">Favorite Genres</h3>
            <div className="flex flex-wrap gap-2">
              {editing
                ? GENRE_OPTIONS.map((genre) => (
                    <button
                      key={genre}
                      onClick={() => toggleGenre(genre)}
                      className={`rounded-full px-3 py-1 text-xs font-semibold transition-all ${
                        favoriteGenres.includes(genre)
                          ? "bg-[var(--mopo-primary)] text-white"
                          : "bg-[var(--mopo-input-bg)] text-[var(--mopo-text-secondary)] border border-[var(--mopo-border)] hover:border-[var(--mopo-primary)]/40"
                      }`}
                    >
                      {genre}
                    </button>
                  ))
                : favoriteGenres.length > 0
                ? favoriteGenres.map((genre) => (
                    <Badge key={genre} variant="secondary">{genre}</Badge>
                  ))
                : <span className="text-sm text-[var(--mopo-muted)]">No genres selected</span>}
            </div>
          </div>
        </CardContent>
      </Card>

      {/* Stats */}
      {statsLoading ? (
        <div className="grid grid-cols-2 md:grid-cols-4 gap-4">
          {Array.from({ length: 4 }).map((_, i) => (
            <Skeleton key={i} className="h-32 w-full" />
          ))}
        </div>
      ) : (
        <div className="grid grid-cols-2 md:grid-cols-4 gap-4">
          <StatCard
            icon={Zap}
            label="Total Points"
            value={gamification?.totalPoints ?? 0}
            iconColor="var(--mopo-accent)"
          />
          <StatCard
            icon={Star}
            label="Fan Level"
            value={gamification?.fanLevel ?? "Newcomer"}
            iconColor="var(--mopo-primary)"
          />
          <StatCard
            icon={Flame}
            label="Login Streak"
            value={gamification?.loginStreak ?? 0}
            iconColor="#10b981"
          />
          <StatCard
            icon={Award}
            label="Badges"
            value={gamification?.badges?.length ?? 0}
            iconColor="#a855f7"
          />
        </div>
      )}

      {/* Badges */}
      {gamification?.badges && gamification.badges.length > 0 && (
        <Card>
          <CardHeader className="border-b border-[var(--mopo-border)]">
            <CardTitle className="flex items-center gap-2">
              <Award className="h-5 w-5 text-[var(--mopo-accent)]" /> Badges ({gamification.badges.length})
            </CardTitle>
          </CardHeader>
          <CardContent className="pt-6">
            <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 gap-4">
              {gamification.badges.map((badge, idx) => (
                <motion.div
                  key={badge.id}
                  initial={{ opacity: 0, scale: 0.8 }}
                  animate={{ opacity: 1, scale: 1 }}
                  transition={{ delay: idx * 0.05 }}
                  whileHover={{ scale: 1.1, y: -4 }}
                  className="flex flex-col items-center text-center p-4 rounded-[var(--radius-xl)] border border-[var(--mopo-border)] bg-gradient-to-br from-[var(--mopo-primary)]/10 to-[var(--mopo-accent)]/5 hover:border-[var(--mopo-primary)]/40 transition-all"
                >
                  <div className="text-4xl mb-2">{badge.badgeIcon || "🏆"}</div>
                  <p className="text-sm font-bold line-clamp-2">{badge.badgeName}</p>
                  {badge.badgeDescription && (
                    <p className="text-[10px] text-[var(--mopo-muted)] mt-2 line-clamp-2">{badge.badgeDescription}</p>
                  )}
                  <p className="text-[10px] text-[var(--mopo-muted)] mt-3 font-medium">
                    {new Date(badge.earnedAt).toLocaleDateString()}
                  </p>
                </motion.div>
              ))}
            </div>
          </CardContent>
        </Card>
      )}

      {/* Recent Activity */}
      <Card>
        <CardHeader className="border-b border-[var(--mopo-border)]">
          <CardTitle className="flex items-center gap-2">
            <Clock className="h-5 w-5 text-[var(--mopo-primary)]" /> Recent Activity
          </CardTitle>
        </CardHeader>
        <CardContent className="pt-6">
          {activityLoading ? (
            <div className="space-y-4">
              {Array.from({ length: 4 }).map((_, i) => (
                <Skeleton key={i} className="h-14 w-full rounded-lg" />
              ))}
            </div>
          ) : activities.length === 0 ? (
            <div className="text-center py-12">
              <Clock className="h-12 w-12 text-[var(--mopo-muted)]/30 mx-auto mb-3" />
              <p className="text-[var(--mopo-muted)]">No recent activity</p>
              <p className="text-xs text-[var(--mopo-muted)] mt-1">Start engaging with movies to see activity here!</p>
            </div>
          ) : (
            <div className="space-y-2">
              {activities.slice(0, 10).map((activity, idx) => {
                const Icon = activityIcons[activity.type] ?? Zap;
                return (
                  <motion.div
                    key={activity.id}
                    initial={{ opacity: 0, x: -10 }}
                    animate={{ opacity: 1, x: 0 }}
                    transition={{ delay: idx * 0.05 }}
                    className="flex items-center gap-3 p-3 rounded-[var(--radius-md)] hover:bg-[var(--mopo-input-bg)]/40 transition-colors"
                  >
                    <div className="flex h-10 w-10 items-center justify-center rounded-full bg-[var(--mopo-input-bg)]/60 flex-shrink-0">
                      <Icon className="h-5 w-5 text-[var(--mopo-primary)]" />
                    </div>
                    <div className="flex-1 min-w-0">
                      <p className="text-sm">
                        <span className="text-[var(--mopo-text-secondary)]">{activity.message}</span>
                        {activity.movieTitle && (
                          <span className="font-semibold text-[var(--mopo-accent)] ml-1">{activity.movieTitle}</span>
                        )}
                      </p>
                    </div>
                    <span className="text-xs text-[var(--mopo-muted)] flex-shrink-0 whitespace-nowrap">
                      {new Date(activity.createdAt).toLocaleDateString()}
                    </span>
                  </motion.div>
                );
              })}
            </div>
          )}
        </CardContent>
      </Card>
    </motion.div>
  );
}
