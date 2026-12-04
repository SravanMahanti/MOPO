"use client";

import { useState } from "react";
import { useQuery, useMutation } from "@tanstack/react-query";
import { motion } from "framer-motion";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Badge } from "@/components/ui/badge";
import { Skeleton } from "@/components/ui/skeleton";
import { Heart, Search } from "lucide-react";
import { api } from "@/lib/api";
import { fetchAllMoviesForSelect } from "@/lib/movies-list";
import Link from "next/link";
import { useAuthStore } from "@/stores/auth-store";
import { cn } from "@/lib/utils";

interface SelectMovie {
  id: string;
  title: string;
  posterUrl?: string;
  durationMinutes?: number;
}

interface SceneReaction {
  timestamp: number;
  emotion: string;
  emoji: string;
}

interface SceneHeatmap {
  segments: Array<{
    startTime: number;
    endTime: number;
    dominantEmotion: string;
    intensity: number;
    color: string;
  }>;
}

interface DirectorAlignment {
  score: number;
  message: string;
}

/** apiEmotion must match SceneReaction.Emotion (lowercase): happy, sad, tense, excited, bored, scared */
const emotionButtons = [
  { emoji: "😊", label: "Happy", color: "bg-green-500", apiEmotion: "happy" as const },
  { emoji: "😢", label: "Sad", color: "bg-blue-500", apiEmotion: "sad" as const },
  { emoji: "😰", label: "Tense", color: "bg-red-500", apiEmotion: "tense" as const },
  { emoji: "🤩", label: "Excited", color: "bg-yellow-500", apiEmotion: "excited" as const },
  { emoji: "😴", label: "Bored", color: "bg-gray-500", apiEmotion: "bored" as const },
  { emoji: "😱", label: "Scared", color: "bg-purple-500", apiEmotion: "scared" as const },
];

const container = { hidden: { opacity: 0 }, show: { opacity: 1, transition: { staggerChildren: 0.06 } } };
const item = { hidden: { opacity: 0, y: 20 }, show: { opacity: 1, y: 0 } };

export default function SceneVibesPage() {
  const [selectedMovieId, setSelectedMovieId] = useState<string>("");
  const [currentTimestamp, setCurrentTimestamp] = useState(0);
  const [reactions, setReactions] = useState<SceneReaction[]>([]);
  const { isAuthenticated } = useAuthStore();
  const [authNote, setAuthNote] = useState<string | null>(null);

  // Movies list
  const moviesQuery = useQuery({
    queryKey: ["movies-list", "scene-vibes"],
    queryFn: async (): Promise<SelectMovie[]> => {
      const rows = await fetchAllMoviesForSelect();
      return rows.map((m) => ({
        id: String(m.id),
        title: m.title,
        posterUrl: m.posterUrl,
        durationMinutes: m.runtimeMinutes ?? 120,
      }));
    },
  });

  // Record reaction
  const recordReactionMutation = useMutation({
    mutationFn: async (apiEmotion: string) => {
      await api.post<{ success?: boolean; data?: unknown }>("/api/v1/b2c/ai/scene-reaction", {
        movieId: Number(selectedMovieId),
        timestampSeconds: currentTimestamp,
        emotion: apiEmotion,
      });
      return apiEmotion;
    },
    onSuccess: (apiEmotion) => {
      const emotionObj = emotionButtons.find((e) => e.apiEmotion === apiEmotion);
      if (emotionObj) {
        setReactions((prev) => [
          ...prev,
          {
            timestamp: currentTimestamp,
            emotion: emotionObj.label,
            emoji: emotionObj.emoji,
          },
        ]);
      }
    },
  });

  // Get heatmap
  const heatmapQuery = useQuery({
    queryKey: ["scene-heatmap", selectedMovieId],
    queryFn: async (): Promise<SceneHeatmap | null> => {
      if (!selectedMovieId) return null;
      const response = await api.get<{
        success: boolean;
        data: Array<{
          timestamp: number;
          totalReactions: number;
          emotions: Record<string, number>;
        }>;
      }>(`/api/v1/b2c/ai/scene-heatmap/${selectedMovieId}`);
      const points = response.data ?? [];
      const durationSec = (moviesQuery.data?.find((m) => m.id === selectedMovieId)?.durationMinutes ?? 120) * 60;
      if (points.length === 0) return { segments: [] };

      const sorted = [...points].sort((a, b) => a.timestamp - b.timestamp);
      const emotionColors: Record<string, string> = {
        happy: "#22c55e",
        sad: "#3b82f6",
        tense: "#ef4444",
        excited: "#eab308",
        bored: "#6b7280",
        scared: "#a855f7",
      };

      const segments = sorted.map((pt, i) => {
        const start = pt.timestamp;
        const end = i < sorted.length - 1 ? sorted[i + 1].timestamp : durationSec;
        let dominant = "bored";
        let max = 0;
        for (const [k, v] of Object.entries(pt.emotions ?? {})) {
          if (v > max) {
            max = v;
            dominant = k;
          }
        }
        const intensity = Math.min(1, (pt.totalReactions || 1) / 8);
        return {
          startTime: start,
          endTime: Math.max(end, start + 1),
          dominantEmotion: dominant,
          intensity,
          color: emotionColors[dominant] ?? "#6b7280",
        };
      });

      return { segments };
    },
    enabled: !!selectedMovieId && !!moviesQuery.data,
  });

  // Get director alignment
  const alignmentQuery = useQuery({
    queryKey: ["director-alignment", selectedMovieId],
    queryFn: async (): Promise<DirectorAlignment | null> => {
      if (!selectedMovieId) return null;
      const response = await api.get<{
        success: boolean;
        data: Record<string, unknown>;
      }>(`/api/v1/b2c/ai/director-alignment/${selectedMovieId}`);
      const d = response.data;
      if (!d || typeof d !== "object") return null;
      if ("error" in d && d.error) return null;
      const score = Number(d.alignmentScore ?? d.score ?? 0);
      const message = String(d.analysis ?? d.message ?? "");
      return { score, message };
    },
    enabled: !!selectedMovieId,
  });

  const selectedMovie = moviesQuery.data?.find((m) => m.id === selectedMovieId);
  const duration = selectedMovie?.durationMinutes || 120;

  const handleEmotionClick = (apiEmotion: string) => {
    if (!isAuthenticated) {
      setAuthNote("Sign in to record your reaction.");
      return;
    }
    setAuthNote(null);
    recordReactionMutation.mutate(apiEmotion);
  };

  const getProgressPercentage = () => (currentTimestamp / (duration * 60)) * 100;

  return (
    <div className="pb-20 md:pb-8">
      {/* Header */}
      <div className="mb-8">
        <div className="flex items-center gap-3 mb-2">
          <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-gradient-to-br from-pink-500/20 to-red-500/20">
            <Heart className="h-6 w-6 text-red-400" />
          </div>
          <h1 className="text-3xl font-bold text-white">Scene Vibes 💓</h1>
        </div>
        <p className="text-[var(--mopo-text-secondary)] ml-[52px]">Record your emotions during a film and see how they align with the director's vision.</p>
      </div>

      {/* Movie Selector */}
      <Card className="mb-8 border-[var(--mopo-border)]">
        <CardHeader>
          <CardTitle className="text-white">Select a Movie</CardTitle>
          <CardDescription>Choose a film to record your emotional reactions.</CardDescription>
        </CardHeader>
        <CardContent>
          <div className="relative">
            <Search className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-[var(--mopo-muted)]" />
            <select
              value={selectedMovieId}
              onChange={(e) => {
                setSelectedMovieId(e.target.value);
                setCurrentTimestamp(0);
                setReactions([]);
              }}
              className="w-full pl-9 pr-4 py-2.5 rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-navbar-start)] text-[var(--mopo-text-primary)] focus:border-[var(--mopo-primary)] focus:outline-none focus:ring-1 focus:ring-[var(--mopo-primary)]"
            >
              <option value="">Choose a movie...</option>
              {moviesQuery.data?.map((movie) => (
                <option key={movie.id} value={movie.id}>
                  {movie.title}
                </option>
              ))}
            </select>
          </div>
        </CardContent>
      </Card>

      {selectedMovieId && (
        <motion.div variants={container} initial="hidden" animate="show" className="space-y-6">
          {/* Reaction Recording Panel */}
          <motion.div variants={item}>
            <Card className="border-[var(--mopo-border)] bg-gradient-to-br from-[var(--mopo-primary)]/5 to-[var(--mopo-accent)]/5">
              <CardHeader>
                <CardTitle className="text-white">Record Your Emotions 🎬</CardTitle>
                <CardDescription>Tap emotion buttons at different moments in the film.</CardDescription>
              </CardHeader>
              <CardContent className="space-y-6">
                {/* Timeline scrubber */}
                <div className="space-y-3">
                  <div className="flex items-center justify-between">
                    <label className="text-sm font-medium text-[var(--mopo-text-secondary)]">Movie timeline</label>
                    <span className="text-sm text-[var(--mopo-muted)]">
                      {Math.floor(currentTimestamp / 60)}:{String(currentTimestamp % 60).padStart(2, "0")} / {Math.floor(duration)}:00
                    </span>
                  </div>

                  {/* Scrubber */}
                  <input
                    type="range"
                    min="0"
                    max={duration * 60}
                    value={currentTimestamp}
                    onChange={(e) => setCurrentTimestamp(parseInt(e.target.value))}
                    className="w-full h-2 rounded-lg appearance-none bg-gradient-to-r from-[var(--mopo-primary)]/20 to-[var(--mopo-accent)]/20 cursor-pointer accent-[var(--mopo-primary)]"
                  />

                  {/* Reaction markers on timeline */}
                  <div className="relative h-6 bg-[var(--mopo-navbar-start)] rounded-lg border border-[var(--mopo-border)] overflow-hidden">
                    {reactions.map((reaction, idx) => {
                      const position = (reaction.timestamp / (duration * 60)) * 100;
                      const color =
                        emotionButtons.find((e) => e.label === reaction.emotion)?.color || "bg-gray-500";
                      return (
                        <div
                          key={idx}
                          className={cn("absolute w-2 h-full", color)}
                          style={{ left: `${position}%` }}
                          title={`${reaction.emoji} at ${Math.floor(reaction.timestamp / 60)}:${String(reaction.timestamp % 60).padStart(2, "0")}`}
                        />
                      );
                    })}
                  </div>
                </div>

                {/* Emotion buttons */}
                <div>
                  <p className="text-sm font-medium text-[var(--mopo-text-secondary)] mb-3">Your emotions:</p>
                  <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-6 gap-2">
                    {emotionButtons.map((btn) => (
                      <Button
                        key={btn.label}
                        onClick={() => handleEmotionClick(btn.apiEmotion)}
                        disabled={recordReactionMutation.isPending}
                        variant="outline"
                        className={cn(
                          "border-[var(--mopo-border)] text-[var(--mopo-text-secondary)] hover:border-[var(--mopo-primary)] hover:bg-[var(--mopo-primary)]/5 hover:text-white",
                          recordReactionMutation.isPending && "opacity-50"
                        )}
                      >
                        <div className="flex flex-col items-center gap-1">
                          <span className="text-lg">{btn.emoji}</span>
                          <span className="text-[10px] font-medium">{btn.label}</span>
                        </div>
                      </Button>
                    ))}
                  </div>
                </div>
                {authNote && (
                  <p className="text-sm text-[var(--mopo-text-secondary)] mt-3">
                    {authNote}{" "}
                    <Link href="/auth/login" className="text-[var(--mopo-primary)] underline">
                      Sign in
                    </Link>
                  </p>
                )}

                {/* Recorded reactions list */}
                {reactions.length > 0 && (
                  <div className="p-3 rounded-lg bg-black/30 border border-[var(--mopo-border)]">
                    <p className="text-sm font-medium text-white mb-2">
                      Reactions recorded: <span className="text-[var(--mopo-primary)]">{reactions.length}</span>
                    </p>
                    <div className="flex flex-wrap gap-2">
                      {reactions.map((reaction, idx) => (
                        <Badge
                          key={idx}
                          variant="secondary"
                          className="border-[var(--mopo-border)] text-[var(--mopo-text-secondary)]"
                        >
                          {reaction.emoji} {Math.floor(reaction.timestamp / 60)}:{String(reaction.timestamp % 60).padStart(2, "0")}
                        </Badge>
                      ))}
                    </div>
                  </div>
                )}
              </CardContent>
            </Card>
          </motion.div>

          {/* Heatmap Visualization */}
          {heatmapQuery.data && heatmapQuery.data.segments.length > 0 && (
            <motion.div variants={item}>
              <Card className="border-[var(--mopo-border)]">
                <CardHeader>
                  <CardTitle className="text-white">Emotional Heatmap</CardTitle>
                  <CardDescription>Your emotional journey visualized across the film timeline.</CardDescription>
                </CardHeader>
                <CardContent>
                  <div className="space-y-4">
                    {/* Heatmap bar */}
                    <div className="flex h-12 rounded-lg overflow-hidden border border-[var(--mopo-border)]">
                      {heatmapQuery.data.segments.map((segment, idx) => {
                        const span = Math.max(segment.endTime - segment.startTime, 1);
                        return (
                        <div
                          key={idx}
                          className="h-full min-w-[2px]"
                          style={{
                            flexGrow: span,
                            flexBasis: 0,
                            backgroundColor: segment.color,
                            opacity: 0.5 + (segment.intensity * 0.5),
                          }}
                          title={`${segment.dominantEmotion} (${Math.round((segment.endTime - segment.startTime) / 60)}min)`}
                        />
                      );})}
                    </div>

                    {/* Legend */}
                    <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-6 gap-3">
                      {emotionButtons.map((btn) => (
                        <div key={btn.label} className="flex items-center gap-2">
                          <div className={cn("w-3 h-3 rounded-full", btn.color)} />
                          <span className="text-xs text-[var(--mopo-text-secondary)]">{btn.emoji} {btn.label}</span>
                        </div>
                      ))}
                    </div>
                  </div>
                </CardContent>
              </Card>
            </motion.div>
          )}

          {/* Director Alignment Score */}
          {alignmentQuery.data && (
            <motion.div variants={item}>
              <Card className="border-[var(--mopo-border)] bg-gradient-to-br from-[var(--mopo-primary)]/5 to-[var(--mopo-accent)]/5">
                <CardHeader>
                  <CardTitle className="text-white">Director Alignment Score 🎥</CardTitle>
                </CardHeader>
                <CardContent>
                  <div className="flex flex-col items-center gap-8 py-4">
                    {/* Circular gauge */}
                    <div className="relative w-48 h-48 flex items-center justify-center">
                      <svg viewBox="0 0 120 120" className="w-full h-full -rotate-90">
                        <circle cx="60" cy="60" r="50" fill="none" stroke="var(--mopo-border)" strokeWidth="8" />
                        <circle
                          cx="60"
                          cy="60"
                          r="50"
                          fill="none"
                          stroke="url(#scoreGradient)"
                          strokeWidth="8"
                          strokeDasharray={`${(alignmentQuery.data.score / 100) * 314} 314`}
                          strokeLinecap="round"
                        />
                        <defs>
                          <linearGradient id="scoreGradient" x1="0%" y1="0%" x2="100%" y2="100%">
                            <stop offset="0%" stopColor="var(--mopo-primary)" />
                            <stop offset="100%" stopColor="var(--mopo-accent)" />
                          </linearGradient>
                        </defs>
                      </svg>
                      <div className="absolute flex flex-col items-center">
                        <span className="text-5xl font-bold text-[var(--mopo-primary)]">
                          {alignmentQuery.data.score}
                        </span>
                        <span className="text-xs text-[var(--mopo-text-secondary)] mt-2">% aligned</span>
                      </div>
                    </div>

                    {/* Message */}
                    <p className="text-center text-[var(--mopo-text-secondary)] leading-relaxed">
                      {alignmentQuery.data.message}
                    </p>

                    <Badge className="bg-[var(--mopo-primary)]/20 text-[var(--mopo-primary)]">
                      ✨ Your emotions matched the director's vision!
                    </Badge>
                  </div>
                </CardContent>
              </Card>
            </motion.div>
          )}

          {/* Loading states */}
          {heatmapQuery.isLoading && (
            <Card className="border-[var(--mopo-border)]">
              <CardContent className="pt-6">
                <Skeleton className="h-12 w-full mb-4" />
                <Skeleton className="h-20 w-full" />
              </CardContent>
            </Card>
          )}

          {/* A movie is picked but no scene data loaded (e.g. signed out) —
              explain instead of leaving a blank space. */}
          {selectedMovieId &&
            !heatmapQuery.isLoading &&
            !alignmentQuery.isLoading &&
            !(heatmapQuery.data && heatmapQuery.data.segments.length > 0) &&
            !alignmentQuery.data && (
              <Card className="border-[var(--mopo-border)]">
                <CardContent className="pt-6">
                  <p className="text-sm text-[var(--mopo-text-secondary)]">
                    {isAuthenticated
                      ? "Scene reactions aren't available for this movie yet."
                      : "Sign in to see the scene heatmap and director alignment for this movie."}{" "}
                    {!isAuthenticated && (
                      <Link href="/auth/login" className="text-[var(--mopo-primary)] underline">
                        Sign in
                      </Link>
                    )}
                  </p>
                </CardContent>
              </Card>
            )}
        </motion.div>
      )}
    </div>
  );
}
