"use client";

import { useState } from "react";
import { useQuery, useMutation } from "@tanstack/react-query";
import { motion } from "framer-motion";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Badge } from "@/components/ui/badge";
import { Skeleton } from "@/components/ui/skeleton";
import { Brain, Film, ChevronDown, Sparkles, ArrowDown } from "lucide-react";
import { api } from "@/lib/api";
import type { ApiResponse } from "@/lib/types";
import Link from "next/link";
import { useAuthStore } from "@/stores/auth-store";
import { MoodVoiceInput } from "@/components/mood-voice-input";
import { cn } from "@/lib/utils";

interface Movie {
  id: string;
  title: string;
  year: number;
  genre: string;
  posterUrl?: string;
  reason: string;
  emotionalRole: string;
}

interface Journey {
  id: string;
  mood: string;
  createdAt: string;
  movies: Movie[];
}

const moodQuickButtons = [
  { emoji: "😊", label: "Happy", mood: "happy" },
  { emoji: "😢", label: "Sad", mood: "sad" },
  { emoji: "😤", label: "Stressed", mood: "stressed" },
  { emoji: "🎉", label: "Excited", mood: "excited" },
  { emoji: "😴", label: "Bored", mood: "bored" },
  { emoji: "💔", label: "Heartbroken", mood: "heartbroken" },
  { emoji: "😨", label: "Anxious", mood: "anxious" },
];

const emotionalRoleBadgeColors: Record<string, string> = {
  Catharsis: "bg-purple-500/20 text-purple-300",
  Comfort: "bg-orange-500/20 text-orange-300",
  Uplift: "bg-yellow-500/20 text-yellow-300",
  Escape: "bg-blue-500/20 text-blue-300",
  Reflection: "bg-green-500/20 text-green-300",
  Adrenaline: "bg-red-500/20 text-red-300",
  Perspective: "bg-cyan-500/20 text-cyan-300",
  Validation: "bg-pink-500/20 text-pink-300",
};

interface MoodJourneyHistoryRow {
  journeyId: number;
  mood: string;
  filmCount: number;
  createdAt: string;
}

function capitalizeRole(role: string): string {
  if (!role) return "Film";
  const lower = role.toLowerCase();
  return lower.charAt(0).toUpperCase() + lower.slice(1);
}

function mapMoodJourneyApiToUi(raw: Record<string, unknown>): Journey {
  const films = (raw.films ?? raw.journey ?? []) as unknown[];
  const movies: Movie[] = Array.isArray(films)
    ? films.map((f) => {
        const row = f as Record<string, unknown>;
        const roleRaw = String(row.emotionalRole ?? "");
        return {
          id: String(row.movieId ?? row.id ?? ""),
          title: String(row.title ?? "Unknown"),
          year:
            typeof row.year === "number"
              ? row.year
              : parseInt(String(row.year ?? ""), 10) || new Date().getFullYear(),
          genre: String(row.genre ?? "—"),
          posterUrl: row.posterUrl as string | undefined,
          reason: String(row.reason ?? row.aiReason ?? ""),
          emotionalRole: capitalizeRole(roleRaw),
        };
      })
    : [];
  return {
    id: String(raw.journeyId ?? ""),
    mood: String(raw.mood ?? ""),
    createdAt: String(raw.createdAt ?? new Date().toISOString()),
    movies,
  };
}

const container = { hidden: { opacity: 0 }, show: { opacity: 1, transition: { staggerChildren: 0.06 } } };
const item = { hidden: { opacity: 0, y: 20 }, show: { opacity: 1, y: 0 } };

export default function MoodJourneyPage() {
  const [moodInput, setMoodInput] = useState("");
  const [selectedMood, setSelectedMood] = useState<string>("");
  const [historyExpanded, setHistoryExpanded] = useState(false);
  const { isAuthenticated } = useAuthStore();
  const [authNote, setAuthNote] = useState<string | null>(null);
  // BR-14(b) — generation failures were silent; the message is shown below.
  const [generateError, setGenerateError] = useState<string | null>(null);

  // Fetch mood journey
  const generateJourneyMutation = useMutation({
    mutationFn: async (mood: string) => {
      const trimmed = mood.trim();
      const response = await api.post<ApiResponse<Record<string, unknown>>>("/api/v1/b2c/ai/mood-journey", {
        mood: trimmed,
      });
      return mapMoodJourneyApiToUi((response.data ?? {}) as Record<string, unknown>);
    },
    onError: (e: Error) =>
      setGenerateError(e.message || "Could not generate your journey. Please try again."),
    onMutate: () => setGenerateError(null),
  });

  // Fetch history
  const historyQuery = useQuery({
    queryKey: ["mood-journey-history"],
    queryFn: async () => {
      const response = await api.get<ApiResponse<MoodJourneyHistoryRow[]>>("/api/v1/b2c/ai/mood-journey/history");
      const rows = response.data;
      return Array.isArray(rows) ? rows : [];
    },
  });

  const handleQuickMood = (mood: string) => {
    if (!isAuthenticated) {
      setAuthNote("Sign in to generate your film journey.");
      return;
    }
    setAuthNote(null);
    setSelectedMood(mood);
    generateJourneyMutation.mutate(mood);
  };

  const handleSubmit = () => {
    if (!isAuthenticated) {
      setAuthNote("Sign in to generate your film journey.");
      return;
    }
    setAuthNote(null);
    if (moodInput.trim()) {
      generateJourneyMutation.mutate(moodInput);
    }
  };

  const journey = generateJourneyMutation.data;
  const isLoading = generateJourneyMutation.isPending;

  return (
    <div className="pb-20 md:pb-8">
      {/* Header */}
      <div className="mb-8">
        <div className="flex items-center gap-3 mb-2">
          <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-gradient-to-br from-[var(--mopo-primary)]/20 to-[var(--mopo-accent)]/20">
            <Brain className="h-6 w-6 text-[var(--mopo-primary)]" />
          </div>
          <h1 className="text-3xl font-bold text-white">Mood Journey 🎬</h1>
        </div>
        <p className="text-[var(--mopo-text-secondary)] ml-[52px]">Tell us how you're feeling, and we'll craft the perfect film sequence for your emotional journey.</p>
      </div>

      {/* Mood Input Section */}
      <Card className="mb-8 border-[var(--mopo-border)] bg-gradient-to-br from-[var(--mopo-primary)]/5 to-[var(--mopo-accent)]/5">
        <CardHeader>
          <CardTitle className="text-white">What's on your mind?</CardTitle>
          <CardDescription>Share your mood and we'll find the perfect films for your emotional journey.</CardDescription>
        </CardHeader>
        <CardContent className="space-y-6">
          {/* Textarea with gradient border.
              BR-14(a): the gradient wrapper used to be `absolute inset-0`
              inside a height-less relative parent, so the whole input
              collapsed to 0px and overlapped the section below. The wrapper
              is now in normal flow (p-[2px] gradient ring) and the textarea
              keeps its own h-32 height. */}
          <div className="rounded-lg bg-gradient-to-r from-[var(--mopo-primary)]/50 to-[var(--mopo-accent)]/50 p-[2px]">
            <textarea
              id="mood-input"
              aria-label="Your mood — type it, or use the Speak button below"
              value={moodInput}
              onChange={(e) => setMoodInput(e.target.value)}
              placeholder="Tell me how you're feeling right now — type it, or tap Speak below and tell your story..."
              className="h-32 w-full rounded-[6px] border-0 bg-[var(--mopo-navbar-start)] p-4 text-[var(--mopo-text-primary)] placeholder:text-[var(--mopo-muted)] focus:outline-none resize-none"
            />
          </div>

          {/* Voice input (Web Speech API): dictation streams into the same
              text box above and stays editable before submit. */}
          <MoodVoiceInput value={moodInput} onChange={setMoodInput} disabled={isLoading} />

          {/* Quick mood buttons */}
          <div>
            <p className="text-sm font-medium text-[var(--mopo-text-secondary)] mb-3">Quick mood:</p>
            <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-7 gap-2">
              {moodQuickButtons.map((btn) => (
                <Button
                  key={btn.mood}
                  onClick={() => handleQuickMood(btn.mood)}
                  disabled={isLoading}
                  variant={selectedMood === btn.mood ? "default" : "outline"}
                  className={cn(
                    "text-sm font-medium",
                    selectedMood === btn.mood
                      ? "bg-[var(--mopo-primary)] hover:bg-[var(--mopo-primary)]/80"
                      : "border-[var(--mopo-border)] text-[var(--mopo-text-secondary)] hover:text-white hover:border-[var(--mopo-primary)] hover:bg-[var(--mopo-primary)]/5"
                  )}
                >
                  <span className="mr-1">{btn.emoji}</span>
                  {btn.label}
                </Button>
              ))}
            </div>
          </div>

          {/* Generate button */}
          <Button
            onClick={handleSubmit}
            disabled={(!moodInput.trim() && !selectedMood) || isLoading}
            className="w-full bg-gradient-to-r from-[var(--mopo-primary)] to-[var(--mopo-accent)] hover:from-[var(--mopo-primary)]/80 hover:to-[var(--mopo-accent)]/80 text-white font-semibold h-12 text-base"
          >
            {isLoading ? (
              <>
                <Sparkles className="h-4 w-4 mr-2 animate-spin" />
                Crafting your journey...
              </>
            ) : (
              <>
                <Brain className="h-4 w-4 mr-2" />
                Generate My Film Journey
              </>
            )}
          </Button>
          {authNote && (
            <p className="text-sm text-[var(--mopo-text-secondary)]">
              {authNote}{" "}
              <Link href="/auth/login" className="text-[var(--mopo-primary)] underline">
                Sign in
              </Link>
            </p>
          )}
          {/* BR-14(b) — show generation failures instead of failing silently. */}
          {generateError && (
            <p role="alert" className="rounded-[var(--radius-md)] border border-red-500/30 bg-red-500/5 px-3 py-2 text-sm text-red-300">
              {generateError}
            </p>
          )}
        </CardContent>
      </Card>

      {/* Loading state */}
      {isLoading && (
        <motion.div initial={{ opacity: 0 }} animate={{ opacity: 1 }} className="space-y-6 mb-8">
          <div className="text-center py-8">
            <div className="inline-flex items-center gap-2 text-[var(--mopo-text-secondary)]">
              <Sparkles className="h-5 w-5 animate-pulse text-[var(--mopo-primary)]" />
              <span className="animate-pulse">Crafting your journey...</span>
            </div>
          </div>
          {[1, 2, 3].map((i) => (
            <Card key={i} className="border-[var(--mopo-border)]">
              <CardContent className="pt-6">
                <Skeleton className="h-48 w-full mb-4" />
                <Skeleton className="h-6 w-1/2 mb-2" />
                <Skeleton className="h-4 w-full" />
              </CardContent>
            </Card>
          ))}
        </motion.div>
      )}

      {/* Journey Results */}
      {journey && !isLoading && (
        <motion.div variants={container} initial="hidden" animate="show" className="space-y-8 mb-8">
          <div className="text-center py-6">
            <p className="text-[var(--mopo-text-secondary)] mb-2">Your emotional journey:</p>
            <h2 className="text-2xl font-bold text-white">{journey.mood}</h2>
          </div>

          {/* Timeline */}
          <div className="space-y-4">
            {(journey.movies ?? []).map((movie, idx) => (
              <motion.div key={`${journey.id}-${idx}-${movie.id}`} variants={item} className="relative">
                <Card className="border-[var(--mopo-border)] overflow-hidden hover:border-[var(--mopo-primary)]/50 transition-colors">
                  <CardContent className="p-6">
                    <div className="grid grid-cols-1 md:grid-cols-[120px_1fr] gap-6">
                      {/* Movie poster */}
                      <div className="flex-shrink-0">
                        <div className="aspect-[2/3] rounded-lg bg-gradient-to-br from-[var(--mopo-primary)]/20 to-[var(--mopo-accent)]/20 flex items-center justify-center border border-[var(--mopo-border)]">
                          {movie.posterUrl ? (
                            <img src={movie.posterUrl} alt={movie.title} className="w-full h-full object-cover rounded-lg" />
                          ) : (
                            <Film className="h-8 w-8 text-[var(--mopo-muted)]" />
                          )}
                        </div>
                      </div>

                      {/* Movie info */}
                      <div className="space-y-4">
                        <div>
                          <h3 className="text-xl font-bold text-white mb-1">{movie.title}</h3>
                          <p className="text-sm text-[var(--mopo-text-secondary)]">
                            {movie.year} • {movie.genre}
                          </p>
                        </div>

                        {/* Emotional role */}
                        <div>
                          <Badge
                            className={cn(
                              "px-3 py-1 text-xs font-semibold",
                              emotionalRoleBadgeColors[movie.emotionalRole] || "bg-[var(--mopo-primary)]/20 text-[var(--mopo-primary)]"
                            )}
                          >
                            {movie.emotionalRole}
                          </Badge>
                        </div>

                        {/* AI reason */}
                        <p className="text-[var(--mopo-text-secondary)] leading-relaxed">
                          <span className="text-[var(--mopo-primary)] font-semibold">Why this film: </span>
                          {movie.reason}
                        </p>
                      </div>
                    </div>
                  </CardContent>
                </Card>

                {/* Arrow to next movie */}
                {idx < (journey.movies ?? []).length - 1 && (
                  <motion.div initial={{ opacity: 0, scale: 0 }} animate={{ opacity: 1, scale: 1 }} className="flex justify-center py-4">
                    <ArrowDown className="h-6 w-6 text-[var(--mopo-primary)]" />
                  </motion.div>
                )}
              </motion.div>
            ))}
          </div>
        </motion.div>
      )}

      {/* History Section */}
      {historyQuery.data && historyQuery.data.length > 0 && (
        <Card className="border-[var(--mopo-border)]">
          <CardHeader>
            <button
              onClick={() => setHistoryExpanded(!historyExpanded)}
              className="flex w-full items-center justify-between hover:opacity-80 transition-opacity"
            >
              <CardTitle className="text-white">Past Journeys</CardTitle>
              <ChevronDown
                className={cn("h-5 w-5 text-[var(--mopo-text-secondary)] transition-transform duration-200", historyExpanded && "rotate-180")}
              />
            </button>
          </CardHeader>
          {historyExpanded && (
            <CardContent>
              <div className="space-y-3 max-h-96 overflow-y-auto">
                {historyQuery.data.map((pastJourney) => (
                  <button
                    key={pastJourney.journeyId}
                    onClick={() => {
                      // BR-14(c) — history re-run used to bypass the sign-in
                      // guard that the generate/quick-mood paths enforce.
                      if (!isAuthenticated) {
                        setAuthNote("Sign in to re-run a past journey.");
                        return;
                      }
                      setAuthNote(null);
                      setMoodInput(pastJourney.mood);
                      generateJourneyMutation.mutate(pastJourney.mood);
                    }}
                    className="w-full text-left p-3 rounded-lg border border-[var(--mopo-border)] hover:border-[var(--mopo-primary)] hover:bg-[var(--mopo-primary)]/5 transition-colors"
                  >
                    <div className="flex items-center justify-between">
                      <div>
                        <p className="text-sm font-medium text-white truncate">{pastJourney.mood}</p>
                        <p className="text-xs text-[var(--mopo-muted)] mt-1">
                          {new Date(pastJourney.createdAt).toLocaleDateString()} • {pastJourney.filmCount} films
                        </p>
                      </div>
                      <span className="text-lg">→</span>
                    </div>
                  </button>
                ))}
              </div>
            </CardContent>
          )}
        </Card>
      )}
    </div>
  );
}
