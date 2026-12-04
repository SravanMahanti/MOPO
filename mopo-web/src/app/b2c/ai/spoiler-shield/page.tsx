"use client";

import { useState } from "react";
import { useQuery, useMutation } from "@tanstack/react-query";
import { motion } from "framer-motion";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Badge } from "@/components/ui/badge";
import { Skeleton } from "@/components/ui/skeleton";
import { Shield, AlertTriangle, CheckCircle, Search, Sparkles } from "lucide-react";
import { api } from "@/lib/api";
import { fetchAllMoviesForSelect } from "@/lib/movies-list";
import Link from "next/link";
import { useAuthStore } from "@/stores/auth-store";
import type { ApiResponse, Movie } from "@/lib/types";
import { cn } from "@/lib/utils";

interface SelectMovie {
  id: string;
  title: string;
  posterUrl?: string;
}

interface SpoilerCheckResult {
  spoilerScore: number;
  spoilerLevel: "safe" | "caution" | "danger";
  detectedSpoilers: Array<{
    text: string;
    severity: "mild" | "moderate" | "severe";
  }>;
  safeVersion: string;
}

interface PersonalizedReview {
  movieId: string;
  title: string;
  review: string;
}

const container = { hidden: { opacity: 0 }, show: { opacity: 1, transition: { staggerChildren: 0.06 } } };
const item = { hidden: { opacity: 0, y: 20 }, show: { opacity: 1, y: 0 } };

function mapSpoilerApiToUi(raw: Record<string, unknown>): SpoilerCheckResult {
  const score = Number(raw.score ?? raw.spoilerScore ?? 0);
  const list = Array.isArray(raw.detectedSpoilers) ? raw.detectedSpoilers : [];
  const detectedSpoilers = list.map((x) => {
    if (typeof x === "string") {
      const severity: "mild" | "moderate" | "severe" =
        score > 70 ? "severe" : score > 40 ? "moderate" : "mild";
      return { text: x, severity };
    }
    const o = x as Record<string, unknown>;
    return {
      text: String(o.text ?? ""),
      severity: (["mild", "moderate", "severe"].includes(String(o.severity))
        ? o.severity
        : score > 70
          ? "severe"
          : score > 40
            ? "moderate"
            : "mild") as "mild" | "moderate" | "severe",
    };
  });
  const spoilerLevel: SpoilerCheckResult["spoilerLevel"] =
    score > 70 ? "danger" : score > 40 ? "caution" : "safe";
  return {
    spoilerScore: score,
    spoilerLevel,
    detectedSpoilers,
    safeVersion: String(raw.safeSnippet ?? raw.safeVersion ?? ""),
  };
}

export default function SpoilerShieldPage() {
  const [activeTab, setActiveTab] = useState<"check" | "reviews">("check");
  const [checkText, setCheckText] = useState("");
  const [selectedMovie, setSelectedMovie] = useState<string>("");
  const [selectedReviewMovie, setSelectedReviewMovie] = useState<string>("");
  const { isAuthenticated } = useAuthStore();
  const [authNote, setAuthNote] = useState<string | null>(null);

  // Spoiler check mutation
  const checkSpoilerMutation = useMutation({
    mutationFn: async () => {
      const response = await api.post<ApiResponse<Record<string, unknown>>>("/api/v1/b2c/ai/spoiler-check", {
        text: checkText,
        movieId: Number(selectedMovie),
      });
      return mapSpoilerApiToUi((response.data ?? {}) as Record<string, unknown>);
    },
  });

  // Movies list query
  const moviesQuery = useQuery({
    queryKey: ["movies-list", "spoiler-shield"],
    queryFn: async (): Promise<SelectMovie[]> => {
      const rows = await fetchAllMoviesForSelect();
      return rows.map((m) => ({
        id: String(m.id),
        title: m.title,
        posterUrl: m.posterUrl,
      }));
    },
  });

  // Watchlist/favorites query
  const watchlistQuery = useQuery({
    queryKey: ["user-watchlist", "social"],
    queryFn: async (): Promise<SelectMovie[]> => {
      try {
        const response = await api.get<ApiResponse<Movie[]>>("/api/v1/social/watchlist");
        const data = response.data;
        if (!Array.isArray(data)) return [];
        return data.map((m) => ({
          id: String(m.id),
          title: m.title,
          posterUrl: m.posterUrl,
        }));
      } catch {
        return [];
      }
    },
  });

  // Personalized review query
  const reviewQuery = useQuery({
    queryKey: ["personalized-review", selectedReviewMovie],
    queryFn: async () => {
      if (!selectedReviewMovie) return null;
      const response = await api.get<{ success: boolean; data: PersonalizedReview }>(
        `/api/v1/b2c/ai/personalized-review/${selectedReviewMovie}`
      );
      return response.data;
    },
    enabled: !!selectedReviewMovie && activeTab === "reviews",
  });

  const handleCheckSpoiler = () => {
    if (!isAuthenticated) {
      setAuthNote("Sign in to check for spoilers.");
      return;
    }
    setAuthNote(null);
    if (checkText.trim() && selectedMovie) {
      checkSpoilerMutation.mutate();
    }
  };

  const result = checkSpoilerMutation.data;
  const isCheckLoading = checkSpoilerMutation.isPending;

  const getSpoilerColor = (level: string) => {
    switch (level) {
      case "safe":
        return "text-green-400";
      case "caution":
        return "text-yellow-400";
      case "danger":
        return "text-red-400";
      default:
        return "text-[var(--mopo-text-secondary)]";
    }
  };

  const getSpoilerBg = (level: string) => {
    switch (level) {
      case "safe":
        return "bg-green-500/10 border-green-500/30";
      case "caution":
        return "bg-yellow-500/10 border-yellow-500/30";
      case "danger":
        return "bg-red-500/10 border-red-500/30";
      default:
        return "bg-[var(--mopo-primary)]/10 border-[var(--mopo-primary)]/30";
    }
  };

  return (
    <div className="pb-20 md:pb-8">
      {/* Header */}
      <div className="mb-8">
        <div className="flex items-center gap-3 mb-2">
          <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-gradient-to-br from-red-500/20 to-orange-500/20">
            <Shield className="h-6 w-6 text-red-400" />
          </div>
          <h1 className="text-3xl font-bold text-white">Spoiler Shield 🛡️</h1>
        </div>
        <p className="text-[var(--mopo-text-secondary)] ml-[52px]">Check for spoilers and get personalized reviews based on your taste.</p>
      </div>

      {/* Tabs */}
      <div className="flex gap-2 mb-8 border-b border-[var(--mopo-border)]">
        <button
          onClick={() => setActiveTab("check")}
          className={cn(
            "px-4 py-3 font-medium border-b-2 transition-colors",
            activeTab === "check"
              ? "border-[var(--mopo-primary)] text-white"
              : "border-transparent text-[var(--mopo-text-secondary)] hover:text-white"
          )}
        >
          Check Text
        </button>
        <button
          onClick={() => setActiveTab("reviews")}
          className={cn(
            "px-4 py-3 font-medium border-b-2 transition-colors",
            activeTab === "reviews"
              ? "border-[var(--mopo-primary)] text-white"
              : "border-transparent text-[var(--mopo-text-secondary)] hover:text-white"
          )}
        >
          Personalized Reviews
        </button>
      </div>

      {/* Tab Content - Check Spoiler */}
      {activeTab === "check" && (
        <motion.div variants={container} initial="hidden" animate="show" className="space-y-6">
          <Card className="border-[var(--mopo-border)]">
            <CardHeader>
              <CardTitle className="text-white">Paste Your Text</CardTitle>
              <CardDescription>We'll check for spoilers related to your selected movie.</CardDescription>
            </CardHeader>
            <CardContent className="space-y-6">
              {/* Textarea */}
              <div>
                <label className="text-sm font-medium text-[var(--mopo-text-secondary)] mb-2 block">Text to check</label>
                <textarea
                  value={checkText}
                  onChange={(e) => setCheckText(e.target.value)}
                  placeholder="Paste a review, comment, or any text you want to check..."
                  className="w-full h-32 rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-navbar-start)] p-4 text-[var(--mopo-text-primary)] placeholder:text-[var(--mopo-muted)] focus:border-[var(--mopo-primary)] focus:outline-none focus:ring-1 focus:ring-[var(--mopo-primary)] resize-none"
                />
              </div>

              {/* Movie selector */}
              <div>
                <label className="text-sm font-medium text-[var(--mopo-text-secondary)] mb-2 block">Select movie</label>
                <div className="relative">
                  <Search className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-[var(--mopo-muted)]" />
                  <select
                    value={selectedMovie}
                    onChange={(e) => setSelectedMovie(e.target.value)}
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
              </div>

              {/* Check button */}
              <Button
                onClick={handleCheckSpoiler}
                disabled={!checkText.trim() || !selectedMovie || isCheckLoading}
                className="w-full bg-gradient-to-r from-red-500 to-orange-500 hover:from-red-500/80 hover:to-orange-500/80 text-white font-semibold h-12"
              >
                {isCheckLoading ? (
                  <>
                    <Sparkles className="h-4 w-4 mr-2 animate-spin" />
                    Scanning for spoilers...
                  </>
                ) : (
                  <>
                    <Shield className="h-4 w-4 mr-2" />
                    Check for Spoilers
                  </>
                )}
              </Button>
              {authNote && (
                <p className="text-sm text-[var(--mopo-text-secondary)] mt-3">
                  {authNote}{" "}
                  <Link href="/auth/login" className="text-[var(--mopo-primary)] underline">
                    Sign in
                  </Link>
                </p>
              )}
            </CardContent>
          </Card>

          {/* Results */}
          {isCheckLoading && (
            <Card className="border-[var(--mopo-border)]">
              <CardContent className="pt-6">
                <div className="space-y-4">
                  <Skeleton className="h-32 w-full" />
                  <Skeleton className="h-12 w-full" />
                </div>
              </CardContent>
            </Card>
          )}

          {result && !isCheckLoading && (
            <motion.div variants={item}>
              <Card className={cn("border-2", getSpoilerBg(result.spoilerLevel))}>
                <CardContent className="pt-6">
                  {/* Spoiler Score Gauge */}
                  <div className="flex flex-col items-center mb-8">
                    <div className="relative w-32 h-32 flex items-center justify-center">
                      <svg viewBox="0 0 120 120" className="w-full h-full -rotate-90">
                        <circle cx="60" cy="60" r="50" fill="none" stroke="var(--mopo-border)" strokeWidth="8" />
                        <circle
                          cx="60"
                          cy="60"
                          r="50"
                          fill="none"
                          stroke="currentColor"
                          strokeWidth="8"
                          strokeDasharray={`${(result.spoilerScore / 100) * 314} 314`}
                          className={getSpoilerColor(result.spoilerLevel)}
                        />
                      </svg>
                      <div className="absolute flex flex-col items-center">
                        <span className={cn("text-4xl font-bold", getSpoilerColor(result.spoilerLevel))}>
                          {result.spoilerScore}
                        </span>
                        <span className="text-xs text-[var(--mopo-text-secondary)] mt-1">spoiler score</span>
                      </div>
                    </div>
                    <div className="mt-4 text-center">
                      <p className={cn("text-lg font-bold uppercase", getSpoilerColor(result.spoilerLevel))}>
                        {result.spoilerLevel === "safe" && "✓ Safe to read"}
                        {result.spoilerLevel === "caution" && "⚠ Caution"}
                        {result.spoilerLevel === "danger" && "✗ Major spoilers"}
                      </p>
                    </div>
                  </div>

                  {/* Detected Spoilers */}
                  {result.detectedSpoilers && result.detectedSpoilers.length > 0 && (
                    <div className="mb-8">
                      <h4 className="text-sm font-semibold text-white mb-3">Spoilers detected:</h4>
                      <div className="space-y-2 max-h-48 overflow-y-auto">
                        {result.detectedSpoilers.map((spoiler, idx) => (
                          <div
                            key={idx}
                            className="p-3 rounded-lg bg-black/30 border border-[var(--mopo-border)]"
                          >
                            <div className="flex items-start gap-2">
                              <AlertTriangle className="h-4 w-4 mt-0.5 text-red-400 flex-shrink-0" />
                              <div>
                                <p className="text-xs font-semibold text-red-300 uppercase mb-1">{spoiler.severity}</p>
                                <p className="text-sm text-[var(--mopo-text-primary)]">{spoiler.text}</p>
                              </div>
                            </div>
                          </div>
                        ))}
                      </div>
                    </div>
                  )}

                  {/* Safe Version */}
                  {result.safeVersion && (
                    <div>
                      <h4 className="text-sm font-semibold text-white mb-3 flex items-center gap-2">
                        <CheckCircle className="h-4 w-4 text-green-400" />
                        Safe version
                      </h4>
                      <p className="text-sm text-[var(--mopo-text-secondary)] leading-relaxed p-3 rounded-lg bg-green-500/5 border border-green-500/20">
                        {result.safeVersion}
                      </p>
                    </div>
                  )}
                </CardContent>
              </Card>
            </motion.div>
          )}
        </motion.div>
      )}

      {/* Tab Content - Personalized Reviews */}
      {activeTab === "reviews" && (
        <motion.div variants={container} initial="hidden" animate="show" className="space-y-6">
          {watchlistQuery.isLoading ? (
            <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
              {[1, 2, 3].map((i) => (
                <Skeleton key={i} className="aspect-[2/3]" />
              ))}
            </div>
          ) : watchlistQuery.data && watchlistQuery.data.length > 0 ? (
            <>
              <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4 mb-8">
                {watchlistQuery.data.map((movie) => (
                  <motion.button
                    key={movie.id}
                    variants={item}
                    onClick={() => setSelectedReviewMovie(movie.id)}
                    className={cn(
                      "rounded-lg overflow-hidden border-2 transition-all hover:scale-105",
                      selectedReviewMovie === movie.id
                        ? "border-[var(--mopo-primary)] ring-2 ring-[var(--mopo-primary)]/50"
                        : "border-[var(--mopo-border)]"
                    )}
                  >
                    <div className="aspect-[2/3] bg-gradient-to-br from-[var(--mopo-primary)]/20 to-[var(--mopo-accent)]/20 flex items-center justify-center">
                      {movie.posterUrl ? (
                        <img src={movie.posterUrl} alt={movie.title} className="w-full h-full object-cover" />
                      ) : (
                        <div className="text-center p-4">
                          <p className="font-medium text-white truncate">{movie.title}</p>
                        </div>
                      )}
                    </div>
                    <div className="p-3 bg-[var(--mopo-navbar-start)] border-t border-[var(--mopo-border)]">
                      <p className="text-sm font-medium text-white truncate">{movie.title}</p>
                    </div>
                  </motion.button>
                ))}
              </div>

              {/* Review */}
              {selectedReviewMovie && (
                <Card className="border-[var(--mopo-border)]">
                  <CardHeader>
                    <CardTitle className="text-white">Your Personalized Review</CardTitle>
                  </CardHeader>
                  <CardContent>
                    {reviewQuery.isLoading ? (
                      <div className="space-y-3">
                        <Skeleton className="h-4 w-full" />
                        <Skeleton className="h-4 w-full" />
                        <Skeleton className="h-4 w-3/4" />
                      </div>
                    ) : reviewQuery.data ? (
                      <div className="space-y-4">
                        <p className="text-[var(--mopo-text-secondary)] leading-relaxed">
                          {reviewQuery.data.review}
                        </p>
                        <Badge className="bg-[var(--mopo-primary)]/20 text-[var(--mopo-primary)]">
                          ✨ Personalized for you
                        </Badge>
                      </div>
                    ) : null}
                  </CardContent>
                </Card>
              )}
            </>
          ) : (
            <Card className="border-[var(--mopo-border)]">
              <CardContent className="pt-8 pb-8 text-center">
                <p className="text-[var(--mopo-text-secondary)]">No movies in your watchlist yet.</p>
                <p className="text-xs text-[var(--mopo-muted)] mt-2">Add movies to get personalized AI reviews!</p>
              </CardContent>
            </Card>
          )}
        </motion.div>
      )}
    </div>
  );
}
