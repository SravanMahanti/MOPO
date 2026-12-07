"use client";

import { useState } from "react";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { motion } from "framer-motion";
import {
  Star, Clock, Calendar, Heart, Bookmark, Play, Send,
  Film, ChevronRight, MessageCircle, Share2, ThumbsUp,
} from "lucide-react";
import { useParams } from "next/navigation";
import Link from "next/link";
import { api, publicGet } from "@/lib/api";
import { formatReleaseDate } from "@/lib/telugu-movies";
import type { ApiResponse, Movie } from "@/lib/types";
import { useAuthStore } from "@/stores/auth-store";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Skeleton } from "@/components/ui/skeleton";
import { Avatar } from "@/components/ui/avatar";
import { Input } from "@/components/ui/input";
import MovieVideosSection from "@/components/movie-videos";
import { BoxOfficeStrip, MovieExtras } from "@/components/movie-extras";
import { MovieGiveawaysSection, MoviePromotionsSection } from "@/components/movie-promos";
import { LiveEventsSectionThemed } from "@/components/live-events-section";

interface Review {
  id: number;
  rating: number;
  reviewText: string;
  userName: string;
  createdAt: string;
  spoiler?: boolean;
  helpfulCount?: number;
}

interface Comment {
  id: number;
  commentText: string;
  userName: string;
  createdAt: string;
  spoiler?: boolean;
}

// CO-5 — the trailer iframe needs an /embed/ URL. The old code only did
// trailerUrl.replace("watch?v=", "embed/"), which breaks youtu.be/<id> and
// youtube.com/shorts/<id> links (the iframe then loads a watch/shorts page,
// not a player). The Videos & interviews section is unaffected: it embeds
// from the backend-extracted youtubeKey, and the backend's
// YoutubeKeyExtractor already handles all of these forms.
function toYouTubeEmbedUrl(url: string): string | null {
  const u = url.trim();
  let key: string | null = null;
  const vMatch = u.match(/[?&]v=([a-zA-Z0-9_-]{11})/);
  if (vMatch) {
    key = vMatch[1];
  } else {
    const m = u.match(/(?:youtu\.be\/|\/shorts\/|\/embed\/|\/live\/|\/v\/)([a-zA-Z0-9_-]{11})/);
    if (m) key = m[1];
  }
  return key ? `https://www.youtube.com/embed/${key}` : null;
}

// Shape of GET /api/v1/movies/:id. The backend returns a detail bundle,
// NOT a bare Movie: data = { movie, reviews, reviewCount, averageRating,
// comments, isFavorited, isInWatchlist, userReview }. The Movie itself is
// nested at data.movie, and the signed-in user's favorite/watchlist flags
// live on the bundle (the backend puts them there, not on the Movie DTO).
// Reading data as the Movie left every field undefined, so the hero
// rendered with no title and no backdrop image.
interface MovieDetailBundle {
  movie?: Movie;
  isFavorited?: boolean;
  isInWatchlist?: boolean;
  // The bundle also carries the reviews + comments (with spoiler flags and
  // helpful counts) — there is no separate GET /movies/{id}/reviews or
  // /comments endpoint, so the page reads them from here.
  reviews?: Review[];
  comments?: Comment[];
  averageRating?: number;
  reviewCount?: number;
}

function StarRating({
  rating,
  onRate,
  interactive = false,
}: {
  rating: number;
  onRate?: (r: number) => void;
  interactive?: boolean;
}) {
  const [hover, setHover] = useState(0);
  // CO-4 — ten stars for the 1–10 scale (smaller stars so ten fit).
  return (
    <div className="flex flex-wrap items-center gap-1">
      {[1, 2, 3, 4, 5, 6, 7, 8, 9, 10].map((star) => (
        <button
          key={star}
          type="button"
          disabled={!interactive}
          onClick={() => onRate?.(star)}
          onMouseEnter={() => interactive && setHover(star)}
          onMouseLeave={() => interactive && setHover(0)}
          className={interactive ? "cursor-pointer" : "cursor-default"}
          aria-label={`Rate ${star} out of 10`}
        >
          <Star
            className={`h-4 w-4 transition-colors ${
              star <= (hover || rating)
                ? "fill-[var(--mopo-accent)] text-[var(--mopo-accent)]"
                : "text-[var(--mopo-muted)]/40"
            }`}
          />
        </button>
      ))}
      {interactive && rating > 0 && (
        <span className="ml-2 text-sm font-semibold text-[var(--mopo-accent)]">
          {rating}/10
        </span>
      )}
    </div>
  );
}

function HeroSkeleton() {
  return (
    <div className="space-y-4">
      <Skeleton className="h-[450px] w-full rounded-[var(--radius-xl)]" />
      <div className="flex gap-6">
        <Skeleton className="h-6 w-32" />
        <Skeleton className="h-6 w-24" />
        <Skeleton className="h-6 w-20" />
      </div>
    </div>
  );
}

export default function MovieDetailPage() {
  const { id } = useParams<{ id: string }>();
  const queryClient = useQueryClient();
  const user = useAuthStore((s) => s.user);
  const [reviewRating, setReviewRating] = useState(0);
  const [reviewText, setReviewText] = useState("");
  const [reviewSpoiler, setReviewSpoiler] = useState(false);
  const [commentText, setCommentText] = useState("");
  const [commentSpoiler, setCommentSpoiler] = useState(false);
  // Reviews marked as spoilers stay hidden until the visitor taps to reveal.
  const [revealedSpoilers, setRevealedSpoilers] = useState<Set<number>>(new Set());
  // Helpful votes the visitor already cast this session (one vote per user,
  // enforced server-side too).
  const [helpfulVoted, setHelpfulVoted] = useState<Set<number>>(new Set());
  // Gentle inline note when a signed-out visitor tries an account action.
  // Never a full-page bounce to /auth/login — only the Studios entry may
  // send someone to login.
  const [authHint, setAuthHint] = useState<{ where: "actions" | "review" | "comment"; text: string } | null>(null);
  const [linkCopied, setLinkCopied] = useState(false);
  // NB-6: favorite/watchlist failures used to fail silently (the mutations
  // had no onError), so the button spun and reverted with no explanation.
  // A failed save now shows this inline, in the same style as the lists
  // page's addError.
  const [saveError, setSaveError] = useState<string | null>(null);

  // Share copies the movie's link. (It had no handler before — a button
  // that did nothing.)
  const shareMovie = async () => {
    const url = typeof window !== "undefined" ? window.location.href : "";
    try {
      await navigator.clipboard.writeText(url);
    } catch {
      // Clipboard unavailable (old browser / permissions) — still show the
      // link so the visitor can copy it by hand.
      window.prompt("Copy this link:", url);
      return;
    }
    setLinkCopied(true);
    window.setTimeout(() => setLinkCopied(false), 2000);
  };

  /** Account actions need a signed-in user. Returns false (and shows the
   * inline note) when signed out, so the caller never fires the API. */
  const requireSignIn = (where: "actions" | "review" | "comment", text: string): boolean => {
    if (user) return true;
    setAuthHint({ where, text });
    return false;
  };

  // Public reads use plain fetch (publicGet), never the api client: the api
  // client turns ANY 401/403 into a hard redirect to /auth/login, and an
  // anonymous visitor opening a movie detail page was bounced to login by
  // the similar-movies 401 alone. Public reads must never bounce anyone.
  // Reviews/comments/similar degrade to empty sections when unavailable
  // (the backend 302s those to /login for anonymous visitors); only the
  // movie itself retries, because without it there is no page.
  const { data: movieData, isLoading } = useQuery({
    queryKey: ["movie", id],
    queryFn: async () => {
      // The single-movie endpoint returns a detail bundle (see
      // MovieDetailBundle), not a bare Movie.
      const data = await publicGet<ApiResponse<MovieDetailBundle | Movie>>(
        `/api/v1/movies/${id}`,
      );
      if (!data) throw new Error("Movie could not be loaded");
      return data;
    },
    retry: 1,
  });

  const { data: similarData } = useQuery({
    queryKey: ["similar-movies", id],
    queryFn: () =>
      // The public similar endpoint. /api/v1/movies/:id/similar is NOT
      // public (401 for anonymous visitors) — that 401 is what bounced the
      // whole detail page to /auth/login.
      publicGet<ApiResponse<Movie[]>>(`/api/v1/recommendations/movies/${id}/similar`),
  });

  // NB-6: the favorite/watchlist endpoints live under /api/v1/social —
  // SocialApiController is @RequestMapping("/api/v1/social"), so the real
  // paths are /api/v1/social/movies/{id}/favorite|watchlist. The old
  // /api/v1/movies/{id}/favorite|watchlist paths are unmapped (MovieApiController
  // has no such endpoints), so the backend answered 404 and the buttons
  // spun and reverted with no error. Proven live Dec 7: the old path 404s,
  // the /social path toggles and the lists update.
  const favoriteMutation = useMutation({
    mutationFn: () => api.post(`/api/v1/social/movies/${id}/favorite`),
    onSuccess: () => {
      setSaveError(null);
      queryClient.invalidateQueries({ queryKey: ["movie", id] });
    },
    onError: (e: Error) =>
      setSaveError(e.message || "Could not save that favorite. Please try again."),
  });

  const watchlistMutation = useMutation({
    mutationFn: () => api.post(`/api/v1/social/movies/${id}/watchlist`),
    onSuccess: () => {
      setSaveError(null);
      queryClient.invalidateQueries({ queryKey: ["movie", id] });
    },
    onError: (e: Error) =>
      setSaveError(e.message || "Could not update your watchlist. Please try again."),
  });

  const reviewMutation = useMutation({
    // Singular /review (not /reviews — that endpoint does not exist).
    // Rating is 1–10 server-side (CO-4: the form now posts 1–10, matching
    // the backend validation); the old 5-star form posted 1–5.
    mutationFn: () =>
      api.post(`/api/v1/movies/${id}/review`, {
        rating: reviewRating,
        reviewText,
        spoiler: reviewSpoiler,
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["movie", id] });
      queryClient.invalidateQueries({ queryKey: ["movie-rating", id] });
      setReviewRating(0);
      setReviewText("");
      setReviewSpoiler(false);
    },
  });

  const commentMutation = useMutation({
    // Singular /comment, field is commentText (not content).
    mutationFn: () =>
      api.post(`/api/v1/movies/${id}/comment`, {
        commentText: commentText.trim(),
        spoiler: commentSpoiler,
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["movie", id] });
      setCommentText("");
      setCommentSpoiler(false);
    },
  });

  const helpfulMutation = useMutation({
    mutationFn: (reviewId: number) =>
      api.post<ApiResponse<{ helpfulCount: number }>>(`/api/v1/reviews/${reviewId}/helpful`),
    onSuccess: (_data, reviewId) => {
      setHelpfulVoted((prev) => new Set(prev).add(reviewId));
      queryClient.invalidateQueries({ queryKey: ["movie", id] });
    },
  });

  // Unwrap the detail bundle: the Movie is nested at data.movie (a bare
  // Movie is accepted too, defensively). Merge the bundle-level
  // favorite/watchlist flags onto it — the backend puts them on the bundle,
  // not on the Movie DTO — so the buttons show the right state.
  const detailBundle = movieData?.data as MovieDetailBundle | Movie | undefined;
  const nestedMovie = (detailBundle as MovieDetailBundle | undefined)?.movie;
  const baseMovie: Movie | undefined = nestedMovie ?? (detailBundle as Movie | undefined);
  const movie: Movie | undefined = baseMovie
    ? {
        ...baseMovie,
        isFavorited:
          (detailBundle as MovieDetailBundle | undefined)?.isFavorited ??
          baseMovie.isFavorited,
        isInWatchlist:
          (detailBundle as MovieDetailBundle | undefined)?.isInWatchlist ??
          baseMovie.isInWatchlist,
      }
    : undefined;
  // Reviews + comments ride inside the detail bundle (no separate
  // /reviews or /comments GET exists — those calls always returned empty).
  const reviews = (detailBundle as MovieDetailBundle | undefined)?.reviews ?? [];
  const comments = (detailBundle as MovieDetailBundle | undefined)?.comments ?? [];
  const similar = similarData?.data ?? [];

  if (isLoading) return <HeroSkeleton />;
  if (!movie) {
    return (
      <div className="flex flex-col items-center justify-center py-24">
        <Film className="h-16 w-16 text-[var(--mopo-muted)] mb-4" />
        <h2 className="text-xl font-bold">Movie not found</h2>
      </div>
    );
  }

  const castList = movie.cast?.split(",").map((c) => c.trim()).filter(Boolean) ?? [];
  const genres = movie.genre?.split(",").map((g) => g.trim()).filter(Boolean) ?? [];

  return (
    <motion.div initial={{ opacity: 0 }} animate={{ opacity: 1 }} className="space-y-8">
      {/* Hero Section */}
      <div className="relative -mx-4 -mt-6 md:-mx-0 md:-mt-0">
        <div className="relative h-[450px] md:h-[520px] overflow-hidden md:rounded-[var(--radius-2xl)] group">
          {(movie.bannerUrl || movie.posterUrl) ? (
            <>
              <img
                src={movie.bannerUrl || movie.posterUrl}
                alt={movie.title}
                className="h-full w-full object-cover blur-sm scale-110 transition-transform duration-300 group-hover:scale-105"
              />
              <div className="absolute inset-0 bg-gradient-to-t from-black/95 via-black/50 to-black/20" />
            </>
          ) : (
            <>
              <div className="h-full w-full bg-gradient-to-br from-[var(--mopo-primary)]/30 via-[var(--mopo-accent)]/10 to-[var(--mopo-bg-start)]" />
              <div className="absolute inset-0 bg-gradient-to-t from-black/90 to-black/10" />
            </>
          )}

          <div className="absolute bottom-0 left-0 right-0 p-6 md:p-10">
            <div className="flex flex-col md:flex-row gap-6 items-start">
              {movie.posterUrl && (
                <motion.div
                  initial={{ opacity: 0, y: 20 }}
                  animate={{ opacity: 1, y: 0 }}
                  transition={{ delay: 0.2 }}
                  className="hidden md:block flex-shrink-0"
                >
                  <img
                    src={movie.posterUrl}
                    alt={movie.title}
                    className="w-[180px] rounded-[var(--radius-lg)] shadow-2xl border-2 border-white/10"
                  />
                </motion.div>
              )}
              <div className="flex-1">
                {movie.tagline && (
                  <p className="text-[var(--mopo-accent)] text-sm font-semibold mb-1">{movie.tagline}</p>
                )}
                <h1 className="text-3xl md:text-5xl font-extrabold text-white tracking-tight">
                  {movie.title || "Untitled movie"}
                </h1>
                <div className="flex flex-wrap gap-3 mt-3">
                  {movie.tmdbRating ? (
                    <div className="flex items-center gap-1 text-[var(--mopo-accent)]">
                      <Star className="h-4 w-4 fill-current" />
                      <span className="font-bold">{movie.tmdbRating.toFixed(1)}</span>
                      {movie.tmdbVoteCount ? (
                        <span className="text-white/50 text-xs">({movie.tmdbVoteCount.toLocaleString()})</span>
                      ) : null}
                    </div>
                  ) : null}
                  {movie.runtimeMinutes ? (
                    <div className="flex items-center gap-1 text-white/70 text-sm">
                      <Clock className="h-4 w-4" /> {movie.runtimeMinutes} min
                    </div>
                  ) : null}
                  {/* Mahaveer Karna showed only "2026" here even though the
                      DB holds 2026-12-04 — slice(0, 4) drops the month and
                      day. Show the full date like the homepage does. */}
                  {movie.releaseDate && (
                    <div className="flex items-center gap-1 text-white/70 text-sm">
                      <Calendar className="h-4 w-4" /> {formatReleaseDate(movie.releaseDate)}
                    </div>
                  )}
                  {movie.certification && (
                    <Badge variant="secondary">{movie.certification}</Badge>
                  )}
                </div>
                <div className="flex flex-wrap gap-2 mt-3">
                  {genres.map((g) => (
                    <Badge key={g} variant="secondary">{g}</Badge>
                  ))}
                </div>
                <div className="flex gap-3 mt-5">
                  <Button
                    onClick={() =>
                      requireSignIn("actions", "Sign in to save movies to your watchlist.") &&
                      watchlistMutation.mutate()
                    }
                    variant={movie.isInWatchlist ? "default" : "secondary"}
                    loading={watchlistMutation.isPending}
                  >
                    <Bookmark className="h-4 w-4" />
                    {movie.isInWatchlist ? "In Watchlist" : "Add to Watchlist"}
                  </Button>
                  <Button
                    onClick={() =>
                      requireSignIn("actions", "Sign in to favorite movies and keep them in one place.") &&
                      favoriteMutation.mutate()
                    }
                    variant={movie.isFavorited ? "default" : "secondary"}
                    loading={favoriteMutation.isPending}
                  >
                    <Heart className={`h-4 w-4 ${movie.isFavorited ? "fill-current" : ""}`} />
                    {movie.isFavorited ? "Favorited" : "Favorite"}
                  </Button>
                  <Button variant="ghost" size="icon" onClick={shareMovie} aria-label="Copy link to this movie">
                    <Share2 className="h-4 w-4" />
                  </Button>
                  {linkCopied && (
                    <span className="self-center text-xs font-medium text-[var(--mopo-accent)]">Link copied</span>
                  )}
                </div>
                {authHint?.where === "actions" && (
                  <p className="mt-3 rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)]/60 px-3 py-2 text-sm text-[var(--mopo-text-secondary)]">
                    {authHint.text}{" "}
                    <Link href="/auth/login" className="font-semibold text-[var(--mopo-primary)] hover:underline">
                      Sign in
                    </Link>
                  </p>
                )}
                {saveError && (
                  <p className="mt-3 rounded-[var(--radius-md)] border border-red-500/30 bg-red-500/5 px-3 py-2 text-sm text-red-300">
                    {saveError}
                  </p>
                )}
              </div>
            </div>
          </div>
        </div>
      </div>

      {/* Description */}
      {movie.description && (
        <motion.div initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: 0.1 }}>
          <Card>
            <CardContent className="pt-6">
              <p className="text-[var(--mopo-text-secondary)] leading-relaxed">{movie.description}</p>
              {movie.director && (
                <p className="mt-4 text-sm">
                  <span className="text-[var(--mopo-muted)]">Director:</span>{" "}
                  <span className="font-semibold">{movie.director}</span>
                </p>
              )}
            </CardContent>
          </Card>
        </motion.div>
      )}

      {/* Box office & awards strip (IMDb small core) — hides itself when
          neither a producer row nor TMDB figures exist. */}
      <BoxOfficeStrip movieId={id} />

      {/* Trailer — CO-5: embed URL is parsed (watch / youtu.be / shorts /
          embed / live / v), so short and Shorts links play inline instead
          of loading a non-embed page in the iframe. An unparseable URL
          falls back to a plain "Watch on YouTube" link. */}
      {movie.trailerUrl && (
        <motion.div initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: 0.2 }}>
          <h2 className="text-xl font-bold mb-4 flex items-center gap-2">
            <Play className="h-5 w-5 text-[var(--mopo-primary)]" /> Trailer
          </h2>
          {toYouTubeEmbedUrl(movie.trailerUrl) ? (
            <div className="relative aspect-video rounded-[var(--radius-xl)] overflow-hidden border border-[var(--mopo-border)]">
              <iframe
                src={toYouTubeEmbedUrl(movie.trailerUrl) as string}
                title={`${movie.title} Trailer`}
                className="h-full w-full"
                allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture"
                allowFullScreen
              />
            </div>
          ) : (
            <a
              href={movie.trailerUrl}
              target="_blank"
              rel="noreferrer"
              className="inline-flex items-center gap-2 rounded-full bg-[var(--mopo-primary)] px-5 py-2.5 text-sm font-semibold text-white"
            >
              <Play className="h-4 w-4" /> Watch Trailer on YouTube
            </a>
          )}
        </motion.div>
      )}

      {/* Videos & interviews (P2) — TMDB official videos + producer-pasted
          content, merged and deduped. Renders only when the movie has
          videos; public section, no login bounce. */}
      <MovieVideosSection movieId={id} />

      {/* Step 5 — giveaways + promotions tied to this movie, and its live
          events. Each section hides itself when there is nothing for this
          movie — no fake cards. */}
      <MovieGiveawaysSection movieId={id} />
      <MoviePromotionsSection movieId={id} />
      <LiveEventsSectionThemed movieId={id} />

      {/* Cast */}
      {castList.length > 0 && (
        <motion.div initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: 0.3 }}>
          <h2 className="text-xl font-bold mb-4">Cast</h2>
          <div className="flex gap-4 overflow-x-auto pb-2">
            {castList.map((actor) => (
              <Link
                key={actor}
                href={`/b2c/people?name=${encodeURIComponent(actor)}`}
                className="flex-shrink-0 text-center group"
              >
                <Avatar name={actor} size="lg" />
                <p className="mt-2 text-sm font-medium w-16 truncate group-hover:text-[var(--mopo-primary)] group-hover:underline">
                  {actor}
                </p>
              </Link>
            ))}
          </div>
        </motion.div>
      )}

      {/* IMDb small core — 1–10 star rating, trivia ("Did you know") and
          memorable quotes. */}
      <MovieExtras movieId={id} />

      {/* Reviews */}
      <motion.div initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: 0.4 }}>
        <Card>
          <CardHeader className="border-b border-[var(--mopo-border)]">
            <CardTitle className="flex items-center gap-2">
              <Star className="h-5 w-5 text-[var(--mopo-accent)] fill-current" /> Reviews & Ratings
            </CardTitle>
          </CardHeader>
          <CardContent className="space-y-6 pt-6">
            {/* Write Review */}
            <div className="rounded-[var(--radius-lg)] border border-[var(--mopo-border)] p-5 bg-[var(--mopo-input-bg)]/40 hover:bg-[var(--mopo-input-bg)]/60 transition-colors">
              <h3 className="text-sm font-bold mb-4">Share Your Thoughts</h3>
              <div className="mb-4">
                <label className="text-xs font-medium text-[var(--mopo-text-secondary)] block mb-2">Your Rating (1–10)</label>
                <StarRating rating={reviewRating} onRate={setReviewRating} interactive />
              </div>
              <textarea
                placeholder="What did you think of this movie?"
                value={reviewText}
                onChange={(e) => setReviewText(e.target.value)}
                className="w-full rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] p-3 text-sm text-[var(--mopo-text-primary)] placeholder:text-[var(--mopo-muted)] focus:outline-none focus:ring-2 focus:ring-[var(--mopo-primary)]/20 min-h-[100px] resize-none"
              />
              <label className="mt-3 flex cursor-pointer items-center gap-2 text-sm text-[var(--mopo-text-secondary)]">
                <input
                  type="checkbox"
                  checked={reviewSpoiler}
                  onChange={(e) => setReviewSpoiler(e.target.checked)}
                  className="h-4 w-4 accent-[var(--mopo-primary)]"
                />
                This review contains spoilers
              </label>
              <div className="mt-3 flex justify-end">
                <motion.div whileHover={reviewRating && reviewText.trim() ? { scale: 1.05 } : {}}>
                  <Button
                    onClick={() =>
                      requireSignIn("review", "Sign in to post a review — it will show under your name.") &&
                      reviewMutation.mutate()
                    }
                    disabled={!reviewRating || !reviewText.trim()}
                    loading={reviewMutation.isPending}
                    className="gap-2"
                  >
                    <Send className="h-4 w-4" /> Post Review
                  </Button>
                </motion.div>
              </div>
              {authHint?.where === "review" && (
                <p className="mt-3 rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)]/60 px-3 py-2 text-sm text-[var(--mopo-text-secondary)]">
                  {authHint.text}{" "}
                  <Link href="/auth/login" className="font-semibold text-[var(--mopo-primary)] hover:underline">
                    Sign in
                  </Link>
                </p>
              )}
            </div>

            {/* Review List */}
            <div className="pt-4">
              <h4 className="text-sm font-bold mb-4">Community Reviews</h4>
              {reviews.length === 0 ? (
                <div className="text-center py-8">
                  <Star className="h-10 w-10 text-[var(--mopo-muted)]/30 mx-auto mb-2" />
                  <p className="text-[var(--mopo-muted)]">No reviews yet. Be the first to share your thoughts!</p>
                </div>
              ) : (
                <div className="space-y-3">
                  {reviews.map((review, idx) => {
                    const isSpoilerHidden =
                      review.spoiler && !revealedSpoilers.has(review.id);
                    const helpfulCount = review.helpfulCount ?? 0;
                    return (
                      <motion.div
                        key={review.id}
                        initial={{ opacity: 0, y: 10 }}
                        animate={{ opacity: 1, y: 0 }}
                        transition={{ delay: idx * 0.05 }}
                        className="rounded-[var(--radius-lg)] border border-[var(--mopo-border)] p-4 hover:bg-[var(--mopo-input-bg)]/30 transition-colors"
                      >
                        <div className="flex items-start gap-3 mb-3">
                          <Avatar name={review.userName} size="sm" />
                          <div className="flex-1 min-w-0">
                            <p className="text-sm font-semibold">{review.userName}</p>
                            <p className="text-xs text-[var(--mopo-muted)]">
                              {new Date(review.createdAt).toLocaleDateString()}
                            </p>
                          </div>
                          <StarRating rating={review.rating} />
                        </div>
                        {isSpoilerHidden ? (
                          <button
                            type="button"
                            onClick={() =>
                              setRevealedSpoilers((prev) => new Set(prev).add(review.id))
                            }
                            className="w-full rounded-[var(--radius-md)] border border-dashed border-[var(--mopo-border)] px-3 py-2 text-left text-sm text-[var(--mopo-text-secondary)] hover:border-[var(--mopo-primary)]"
                          >
                            ⚠️ This review contains spoilers — tap to reveal
                          </button>
                        ) : (
                          <>
                            {review.spoiler && (
                              <span className="mb-2 inline-block rounded-full bg-[var(--mopo-input-bg)] px-2 py-0.5 text-[11px] font-semibold uppercase tracking-wide text-[var(--mopo-muted)]">
                                Contains spoilers
                              </span>
                            )}
                            <p className="text-sm text-[var(--mopo-text-secondary)] leading-relaxed">
                              {review.reviewText}
                            </p>
                          </>
                        )}
                        <div className="mt-3">
                          <button
                            type="button"
                            onClick={() => {
                              if (!user) {
                                setAuthHint({
                                  where: "review",
                                  text: "Sign in to mark a review as helpful.",
                                });
                                return;
                              }
                              if (!helpfulVoted.has(review.id)) helpfulMutation.mutate(review.id);
                            }}
                            disabled={helpfulVoted.has(review.id) || helpfulMutation.isPending}
                            className={`inline-flex items-center gap-1.5 rounded-full border px-3 py-1 text-xs font-semibold transition-colors ${
                              helpfulVoted.has(review.id)
                                ? "border-[var(--mopo-accent)] bg-[var(--mopo-accent)]/15 text-[var(--mopo-accent)]"
                                : "border-[var(--mopo-border)] text-[var(--mopo-muted)] hover:border-[var(--mopo-primary)] hover:text-[var(--mopo-primary)]"
                            }`}
                          >
                            <ThumbsUp className="h-3.5 w-3.5" />
                            Helpful{helpfulCount > 0 ? ` (${helpfulCount})` : ""}
                          </button>
                        </div>
                      </motion.div>
                    );
                  })}
                </div>
              )}
            </div>
          </CardContent>
        </Card>
      </motion.div>

      {/* Comments */}
      <motion.div initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: 0.5 }}>
        <Card>
          <CardHeader className="border-b border-[var(--mopo-border)]">
            <CardTitle className="flex items-center gap-2">
              <MessageCircle className="h-5 w-5 text-[var(--mopo-primary)]" /> Discussion
            </CardTitle>
          </CardHeader>
          <CardContent className="pt-6 space-y-4">
            <div className="flex gap-3">
              <Avatar name={user?.name ?? "User"} size="sm" />
              <div className="flex-1 flex gap-2">
                <Input
                  placeholder="Share your thoughts..."
                  value={commentText}
                  onChange={(e) => setCommentText(e.target.value)}
                  onKeyDown={(e) => {
                    if (e.key === "Enter" && commentText.trim())
                      requireSignIn("comment", "Sign in to join the discussion.") &&
                      commentMutation.mutate();
                  }}
                  className="bg-[var(--mopo-input-bg)]/60"
                />
                <motion.div whileHover={commentText.trim() ? { scale: 1.05 } : {}}>
                  <Button
                    size="icon"
                    onClick={() =>
                      requireSignIn("comment", "Sign in to join the discussion.") &&
                      commentMutation.mutate()
                    }
                    disabled={!commentText.trim()}
                    loading={commentMutation.isPending}
                  >
                    <Send className="h-4 w-4" />
                  </Button>
                </motion.div>
              </div>
            </div>
            <label className="ml-11 flex cursor-pointer items-center gap-2 text-sm text-[var(--mopo-text-secondary)]">
              <input
                type="checkbox"
                checked={commentSpoiler}
                onChange={(e) => setCommentSpoiler(e.target.checked)}
                className="h-4 w-4 accent-[var(--mopo-primary)]"
              />
              This comment contains spoilers
            </label>
            {authHint?.where === "comment" && (
              <p className="rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)]/60 px-3 py-2 text-sm text-[var(--mopo-text-secondary)]">
                {authHint.text}{" "}
                <Link href="/auth/login" className="font-semibold text-[var(--mopo-primary)] hover:underline">
                  Sign in
                </Link>
              </p>
            )}
            {comments.length === 0 ? (
              <div className="text-center py-8">
                <MessageCircle className="h-10 w-10 text-[var(--mopo-muted)]/30 mx-auto mb-2" />
                <p className="text-[var(--mopo-muted)]">No comments yet. Start the conversation!</p>
              </div>
            ) : (
              <div className="space-y-3 pt-4">
                {comments.map((comment, idx) => {
                  const spoilerHidden =
                    comment.spoiler && !revealedSpoilers.has(comment.id);
                  return (
                    <motion.div
                      key={comment.id}
                      initial={{ opacity: 0, y: 5 }}
                      animate={{ opacity: 1, y: 0 }}
                      transition={{ delay: idx * 0.05 }}
                      className="flex gap-3 p-3 rounded-[var(--radius-md)] hover:bg-[var(--mopo-input-bg)]/30 transition-colors"
                    >
                      <Avatar name={comment.userName} size="sm" />
                      <div className="flex-1 min-w-0">
                        <div className="flex items-center gap-2">
                          <span className="text-sm font-semibold">{comment.userName}</span>
                          <span className="text-xs text-[var(--mopo-muted)]">
                            {new Date(comment.createdAt).toLocaleDateString()}
                          </span>
                        </div>
                        {spoilerHidden ? (
                          <button
                            type="button"
                            onClick={() =>
                              setRevealedSpoilers((prev) => new Set(prev).add(comment.id))
                            }
                            className="mt-1 w-full rounded-[var(--radius-md)] border border-dashed border-[var(--mopo-border)] px-3 py-2 text-left text-sm text-[var(--mopo-text-secondary)] hover:border-[var(--mopo-primary)]"
                          >
                            ⚠️ This comment contains spoilers — tap to reveal
                          </button>
                        ) : (
                          <>
                            {comment.spoiler && (
                              <span className="mt-1 inline-block rounded-full bg-[var(--mopo-input-bg)] px-2 py-0.5 text-[11px] font-semibold uppercase tracking-wide text-[var(--mopo-muted)]">
                                Contains spoilers
                              </span>
                            )}
                            <p className="text-sm text-[var(--mopo-text-secondary)] mt-1 leading-relaxed">
                              {comment.commentText}
                            </p>
                          </>
                        )}
                        {/* BR-10 — the comment "like" button had no handler
                            and no backend to call: there is no comment-like
                            or comment-helpful endpoint (the helpful-vote
                            mechanism, POST /reviews/{id}/helpful, is for
                            reviews only, and the detail bundle never returns
                            a comment likeCount). Removed instead of wired to
                            a mechanism that does not exist for comments. */}
                      </div>
                    </motion.div>
                  );
                })}
              </div>
            )}
          </CardContent>
        </Card>
      </motion.div>

      {/* Similar Movies */}
      {similar.length > 0 && (
        <motion.div initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: 0.6 }}>
          <h2 className="text-xl font-bold mb-4 flex items-center gap-2">
            <Film className="h-5 w-5 text-[var(--mopo-primary)]" /> Similar Movies
          </h2>
          <div className="flex gap-4 overflow-x-auto pb-4">
            {similar.map((m) => (
              <Link key={m.id} href={`/b2c/movies/${m.id}`} className="flex-shrink-0 w-[140px] group">
                <div className="relative aspect-[2/3] rounded-[var(--radius-lg)] overflow-hidden bg-[var(--mopo-input-bg)]">
                  {m.posterUrl ? (
                    <img
                      src={m.posterUrl}
                      alt={m.title}
                      className="h-full w-full object-cover transition-transform duration-300 group-hover:scale-110"
                    />
                  ) : (
                    <div className="flex h-full items-center justify-center">
                      <Film className="h-8 w-8 text-[var(--mopo-muted)]" />
                    </div>
                  )}
                </div>
                <p className="mt-2 text-sm font-semibold truncate">{m.title}</p>
              </Link>
            ))}
          </div>
        </motion.div>
      )}
    </motion.div>
  );
}
