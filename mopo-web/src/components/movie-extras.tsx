"use client";

import { useState } from "react";
import Link from "next/link";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { motion } from "framer-motion";
import { Lightbulb, Quote, Star, Send, Trophy, Clapperboard } from "lucide-react";
import { api, publicGet } from "@/lib/api";
import { useAuthStore } from "@/stores/auth-store";
import type {
  ApiResponse,
  BoxOffice,
  MovieQuote,
  MovieRating,
  MovieTrivia,
} from "@/lib/types";
import { Button } from "@/components/ui/button";

/**
 * IMDb small core (frontend, Dec 4, 2026) — trivia ("Did you know"),
 * quotes, the box office & awards strip, and the 1–10 star rating.
 * Reads are public via publicGet (anonymous visitors never bounce to
 * login). Submissions and ratings are account actions: an anonymous
 * visitor gets a gentle inline sign-in note, never a login redirect.
 * Submissions start unapproved — they appear only after an admin approves
 * them, so the form says so plainly.
 */

function formatMoney(value?: number | null): string | null {
  if (value == null || value <= 0) return null;
  if (value >= 1_000_000_000) return `$${(value / 1_000_000_000).toFixed(1)}B`;
  if (value >= 1_000_000) return `$${(value / 1_000_000).toFixed(1)}M`;
  if (value >= 1_000) return `$${(value / 1_000).toFixed(0)}K`;
  return `$${value.toLocaleString("en-US")}`;
}

function SignInNote({ text }: { text: string }) {
  return (
    <p className="mt-3 rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)]/60 px-3 py-2 text-sm text-[var(--mopo-text-secondary)]">
      {text}{" "}
      <Link href="/auth/login" className="font-semibold text-[var(--mopo-primary)] hover:underline">
        Sign in
      </Link>
    </p>
  );
}

/** Box office & awards strip. GET returns 404 when neither a producer row
 * nor TMDB figures exist — publicGet turns that into null and the strip
 * hides itself. The source (TMDB or PRODUCER) is always shown. */
export function BoxOfficeStrip({ movieId }: { movieId: string }) {
  const { data } = useQuery({
    queryKey: ["movie-box-office", movieId],
    queryFn: () => publicGet<ApiResponse<BoxOffice>>(`/api/v1/movies/${movieId}/box-office`),
  });

  const bo = data?.data;
  if (!bo) return null;

  const budget = formatMoney(bo.budget);
  const opening = formatMoney(bo.openingGross);
  const worldwide = formatMoney(bo.worldwideGross);
  if (!budget && !opening && !worldwide && !bo.awardsLine) return null;

  const cells: { label: string; value: string }[] = [];
  if (budget) cells.push({ label: "Budget", value: budget });
  if (opening) cells.push({ label: "Opening", value: opening });
  if (worldwide) cells.push({ label: "Worldwide", value: worldwide });

  return (
    <motion.div initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: 0.15 }}>
      <div className="rounded-[var(--radius-lg)] border border-[var(--mopo-border)] bg-[var(--mopo-card-bg-start)] p-4 md:p-5">
        <div className="flex flex-wrap items-center gap-x-6 gap-y-3">
          <span className="inline-flex items-center gap-2 text-sm font-bold">
            <Clapperboard className="h-4 w-4 text-[var(--mopo-primary)]" /> Box office
          </span>
          {cells.map((c) => (
            <span key={c.label} className="text-sm">
              <span className="text-[var(--mopo-muted)]">{c.label}: </span>
              <span className="font-bold">{c.value}</span>
            </span>
          ))}
          {bo.awardsLine && (
            <span className="inline-flex items-center gap-1.5 text-sm">
              <Trophy className="h-4 w-4 text-[var(--mopo-accent)]" />
              <span className="font-semibold">{bo.awardsLine}</span>
            </span>
          )}
          <span className="ml-auto rounded-full bg-[var(--mopo-input-bg)] px-2 py-0.5 text-[11px] font-semibold uppercase tracking-wide text-[var(--mopo-muted)]">
            Source: {bo.source === "PRODUCER" ? "Producer" : "TMDB"}
          </span>
        </div>
      </div>
    </motion.div>
  );
}

/** 1–10 star input. GET /rating returns {average, voteCount, myRating}
 * (myRating null for anonymous visitors). POST {stars} creates or updates
 * the caller's rating. */
function StarRatingSection({ movieId }: { movieId: string }) {
  const user = useAuthStore((s) => s.user);
  const queryClient = useQueryClient();
  const [hover, setHover] = useState(0);
  const [authNote, setAuthNote] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const { data } = useQuery({
    queryKey: ["movie-rating", movieId],
    queryFn: () => publicGet<ApiResponse<MovieRating>>(`/api/v1/movies/${movieId}/rating`),
  });

  const rateMutation = useMutation({
    mutationFn: (stars: number) =>
      api.post<ApiResponse<{ myRating: number; average: number; voteCount: number }>>(
        `/api/v1/movies/${movieId}/rating`,
        { stars },
      ),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["movie-rating", movieId] });
      queryClient.invalidateQueries({ queryKey: ["movie", movieId] });
      setError(null);
    },
    onError: (e: Error) => setError(e.message || "Could not save your rating."),
  });

  const rating = data?.data;
  const myRating = rating?.myRating ?? 0;
  const average = rating?.average ?? 0;
  const voteCount = rating?.voteCount ?? 0;

  const onRate = (stars: number) => {
    setError(null);
    if (!user) {
      setAuthNote(true);
      return;
    }
    rateMutation.mutate(stars);
  };

  return (
    <div className="rounded-[var(--radius-lg)] border border-[var(--mopo-border)] p-5 bg-[var(--mopo-input-bg)]/40">
      <h3 className="flex items-center gap-2 text-sm font-bold">
        <Star className="h-4 w-4 fill-[var(--mopo-accent)] text-[var(--mopo-accent)]" /> Rate this movie
      </h3>
      <div className="mt-3 flex flex-wrap items-center gap-3">
        <span className="text-2xl font-extrabold">
          {average > 0 ? average.toFixed(1) : "—"}
          <span className="text-sm font-medium text-[var(--mopo-muted)]"> / 10</span>
        </span>
        <span className="text-sm text-[var(--mopo-muted)]">
          {voteCount > 0
            ? `${voteCount} ${voteCount === 1 ? "rating" : "ratings"} from Movie Lovers`
            : "No ratings yet — be the first"}
        </span>
      </div>
      <div className="mt-3 flex flex-wrap items-center gap-1" role="radiogroup" aria-label="Rate this movie out of 10">
        {[1, 2, 3, 4, 5, 6, 7, 8, 9, 10].map((n) => (
          <button
            key={n}
            type="button"
            role="radio"
            aria-checked={myRating === n}
            aria-label={`Rate ${n} out of 10`}
            onClick={() => onRate(n)}
            onMouseEnter={() => setHover(n)}
            onMouseLeave={() => setHover(0)}
            disabled={rateMutation.isPending}
            className="cursor-pointer rounded p-0.5"
          >
            <Star
              className={`h-5 w-5 transition-colors ${
                n <= (hover || myRating)
                  ? "fill-[var(--mopo-accent)] text-[var(--mopo-accent)]"
                  : "text-[var(--mopo-muted)]/40"
              }`}
            />
          </button>
        ))}
        {myRating > 0 && (
          <span className="ml-2 text-sm font-semibold text-[var(--mopo-accent)]">
            You rated it {myRating}/10
          </span>
        )}
      </div>
      {authNote && !user && (
        <SignInNote text="Sign in to rate this movie — your rating counts once per movie." />
      )}
      {error && <p className="mt-2 text-xs text-[var(--mopo-primary)]">{error}</p>}
    </div>
  );
}

function TriviaSection({ movieId }: { movieId: string }) {
  const user = useAuthStore((s) => s.user);
  const [fact, setFact] = useState("");
  const [authNote, setAuthNote] = useState(false);
  const [submitted, setSubmitted] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const { data } = useQuery({
    queryKey: ["movie-trivia", movieId],
    queryFn: () => publicGet<ApiResponse<MovieTrivia[]>>(`/api/v1/movies/${movieId}/trivia`),
  });

  const submitMutation = useMutation({
    mutationFn: () => api.post(`/api/v1/movies/${movieId}/trivia`, { fact: fact.trim() }),
    onSuccess: () => {
      setFact("");
      setSubmitted(true);
      setError(null);
    },
    onError: (e: Error) => setError(e.message || "Could not submit this fact."),
  });

  const trivia = data?.data ?? [];

  return (
    <div>
      <h3 className="flex items-center gap-2 text-sm font-bold">
        <Lightbulb className="h-4 w-4 text-[var(--mopo-accent)]" /> Did you know
      </h3>
      {trivia.length === 0 ? (
        <p className="mt-2 text-sm text-[var(--mopo-muted)]">
          No trivia yet for this movie — share something interesting below.
        </p>
      ) : (
        <ul className="mt-3 space-y-2">
          {trivia.map((t) => (
            <li
              key={t.id}
              className="rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)]/40 px-3 py-2 text-sm leading-relaxed text-[var(--mopo-text-secondary)]"
            >
              {t.fact}
              {t.submittedByName && (
                <span className="block text-xs text-[var(--mopo-muted)]">— {t.submittedByName}</span>
              )}
            </li>
          ))}
        </ul>
      )}
      <div className="mt-3 flex gap-2">
        <input
          type="text"
          value={fact}
          onChange={(e) => {
            setFact(e.target.value);
            setSubmitted(false);
          }}
          placeholder="Share a trivia fact about this movie…"
          className="min-w-0 flex-1 rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] px-3 py-2 text-sm text-[var(--mopo-text-primary)] placeholder:text-[var(--mopo-muted)] focus:outline-none focus:ring-2 focus:ring-[var(--mopo-primary)]/20"
        />
        <Button
          onClick={() => {
            setError(null);
            if (!user) {
              setAuthNote(true);
              return;
            }
            if (fact.trim()) submitMutation.mutate();
          }}
          disabled={!fact.trim()}
          loading={submitMutation.isPending}
        >
          <Send className="h-4 w-4" /> Submit
        </Button>
      </div>
      {submitted && (
        <p className="mt-2 text-xs text-[var(--mopo-accent)]">
          Thanks — your fact was submitted and will appear once approved.
        </p>
      )}
      {authNote && !user && (
        <SignInNote text="Sign in to submit trivia — facts appear once approved." />
      )}
      {error && <p className="mt-2 text-xs text-[var(--mopo-primary)]">{error}</p>}
    </div>
  );
}

function QuotesSection({ movieId }: { movieId: string }) {
  const user = useAuthStore((s) => s.user);
  const [quote, setQuote] = useState("");
  const [character, setCharacter] = useState("");
  const [authNote, setAuthNote] = useState(false);
  const [submitted, setSubmitted] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const { data } = useQuery({
    queryKey: ["movie-quotes", movieId],
    queryFn: () => publicGet<ApiResponse<MovieQuote[]>>(`/api/v1/movies/${movieId}/quotes`),
  });

  const submitMutation = useMutation({
    mutationFn: () =>
      api.post(`/api/v1/movies/${movieId}/quotes`, {
        quote: quote.trim(),
        ...(character.trim() ? { character: character.trim() } : {}),
      }),
    onSuccess: () => {
      setQuote("");
      setCharacter("");
      setSubmitted(true);
      setError(null);
    },
    onError: (e: Error) => setError(e.message || "Could not submit this quote."),
  });

  const quotes = data?.data ?? [];

  return (
    <div>
      <h3 className="flex items-center gap-2 text-sm font-bold">
        <Quote className="h-4 w-4 text-[var(--mopo-accent)]" /> Memorable quotes
      </h3>
      {quotes.length === 0 ? (
        <p className="mt-2 text-sm text-[var(--mopo-muted)]">
          No quotes yet for this movie — add a line you remember.
        </p>
      ) : (
        <ul className="mt-3 space-y-2">
          {quotes.map((q) => (
            <li
              key={q.id}
              className="rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)]/40 px-3 py-2 text-sm leading-relaxed text-[var(--mopo-text-secondary)]"
            >
              <span className="italic">&ldquo;{q.quote}&rdquo;</span>
              {q.character && (
                <span className="block text-xs font-semibold text-[var(--mopo-text-primary)]">
                  — {q.character}
                </span>
              )}
              {q.submittedByName && (
                <span className="block text-xs text-[var(--mopo-muted)]">
                  Shared by {q.submittedByName}
                </span>
              )}
            </li>
          ))}
        </ul>
      )}
      <div className="mt-3 space-y-2">
        <input
          type="text"
          value={quote}
          onChange={(e) => {
            setQuote(e.target.value);
            setSubmitted(false);
          }}
          placeholder="The quote…"
          className="w-full rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] px-3 py-2 text-sm text-[var(--mopo-text-primary)] placeholder:text-[var(--mopo-muted)] focus:outline-none focus:ring-2 focus:ring-[var(--mopo-primary)]/20"
        />
        <div className="flex gap-2">
          <input
            type="text"
            value={character}
            onChange={(e) => setCharacter(e.target.value)}
            placeholder="Who said it? (optional)"
            className="min-w-0 flex-1 rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] px-3 py-2 text-sm text-[var(--mopo-text-primary)] placeholder:text-[var(--mopo-muted)] focus:outline-none focus:ring-2 focus:ring-[var(--mopo-primary)]/20"
          />
          <Button
            onClick={() => {
              setError(null);
              if (!user) {
                setAuthNote(true);
                return;
              }
              if (quote.trim()) submitMutation.mutate();
            }}
            disabled={!quote.trim()}
            loading={submitMutation.isPending}
          >
            <Send className="h-4 w-4" /> Submit
          </Button>
        </div>
      </div>
      {submitted && (
        <p className="mt-2 text-xs text-[var(--mopo-accent)]">
          Thanks — your quote was submitted and will appear once approved.
        </p>
      )}
      {authNote && !user && (
        <SignInNote text="Sign in to submit a quote — quotes appear once approved." />
      )}
      {error && <p className="mt-2 text-xs text-[var(--mopo-primary)]">{error}</p>}
    </div>
  );
}

export function MovieExtras({ movieId }: { movieId: string }) {
  return (
    <motion.section
      initial={{ opacity: 0, y: 10 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ delay: 0.35 }}
      aria-label="Trivia, quotes and ratings"
      className="space-y-6"
    >
      <StarRatingSection movieId={movieId} />
      <TriviaSection movieId={movieId} />
      <QuotesSection movieId={movieId} />
    </motion.section>
  );
}
