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
      <Card className="overflow-hidden">
        <div className="relative h-32 bg-gradient-to-r from-[var(--mopo-primary)]/30 via-[var(--mopo-accent)]/10 to-transparent" />
        <CardContent className="relative -mt-14 pb-6">
          <div className="flex flex-col sm:flex-row items-start sm:items-end gap-4">
            <div className="rounded-full border-4 border-[var(--mopo-bg-start)] shadow-xl">
              <Avatar name={user?.name ?? "User"} size="lg" className="h-24 w-24 text-2xl" />
            </div>
            <div className="flex-1">
              {editing ? (
                <Input
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  className="text-xl font-bold mb-1 max-w-xs"
                />
              ) : (
                <h1 className="text-2xl font-extrabold">{user?.name}</h1>
              )}
              <p className="text-sm text-[var(--mopo-text-secondary)]">{user?.email}</p>
            </div>
            <div className="flex gap-2">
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
                  >
                    <X className="h-4 w-4" /> Cancel
                  </Button>
                  <Button
                    size="sm"
                    onClick={() => updateMutation.mutate()}
                    loading={updateMutation.isPending}
                  >
                    <Save className="h-4 w-4" /> Save
                  </Button>
                </>
              ) : (
                <Button variant="secondary" size="sm" onClick={() => setEditing(true)}>
                  <Edit3 className="h-4 w-4" /> Edit Profile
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
          <CardHeader>
            <CardTitle className="flex items-center gap-2">
              <Award className="h-5 w-5 text-[var(--mopo-accent)]" /> Badges
            </CardTitle>
          </CardHeader>
          <CardContent>
            <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 gap-4">
              {gamification.badges.map((badge) => (
                <motion.div
                  key={badge.id}
                  whileHover={{ scale: 1.05 }}
                  className="flex flex-col items-center text-center p-4 rounded-[var(--radius-lg)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)]/30"
                >
                  <div className="text-3xl mb-2">{badge.badgeIcon || "🏆"}</div>
                  <p className="text-sm font-bold">{badge.badgeName}</p>
                  {badge.badgeDescription && (
                    <p className="text-xs text-[var(--mopo-muted)] mt-1">{badge.badgeDescription}</p>
                  )}
                  <p className="text-[10px] text-[var(--mopo-muted)] mt-2">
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
        <CardHeader>
          <CardTitle className="flex items-center gap-2">
            <Clock className="h-5 w-5 text-[var(--mopo-primary)]" /> Recent Activity
          </CardTitle>
        </CardHeader>
        <CardContent>
          {activityLoading ? (
            <div className="space-y-4">
              {Array.from({ length: 4 }).map((_, i) => (
                <Skeleton key={i} className="h-12 w-full" />
              ))}
            </div>
          ) : activities.length === 0 ? (
            <p className="text-center py-8 text-[var(--mopo-muted)]">No recent activity</p>
          ) : (
            <div className="space-y-3">
              {activities.slice(0, 10).map((activity) => {
                const Icon = activityIcons[activity.type] ?? Zap;
                return (
                  <div key={activity.id} className="flex items-center gap-3 text-sm">
                    <div className="flex h-8 w-8 items-center justify-center rounded-full bg-[var(--mopo-input-bg)]">
                      <Icon className="h-4 w-4 text-[var(--mopo-primary)]" />
                    </div>
                    <div className="flex-1 min-w-0">
                      <span className="text-[var(--mopo-text-secondary)]">{activity.message}</span>
                      {activity.movieTitle && (
                        <span className="font-semibold text-[var(--mopo-accent)]"> {activity.movieTitle}</span>
                      )}
                    </div>
                    <span className="text-xs text-[var(--mopo-muted)] flex-shrink-0">
                      {new Date(activity.createdAt).toLocaleDateString()}
                    </span>
                  </div>
                );
              })}
            </div>
          )}
        </CardContent>
      </Card>
    </motion.div>
  );
}
