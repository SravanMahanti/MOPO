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
import { api } from "@/lib/api";
import type { ApiResponse, PagedResponse, Movie } from "@/lib/types";
import { useAuthStore } from "@/stores/auth-store";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Skeleton } from "@/components/ui/skeleton";
import { Avatar } from "@/components/ui/avatar";
import { Input } from "@/components/ui/input";

interface Review {
  id: number;
  rating: number;
  reviewText: string;
  userName: string;
  createdAt: string;
}

interface Comment {
  id: number;
  content: string;
  userName: string;
  createdAt: string;
  likeCount: number;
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
  return (
    <div className="flex gap-1">
      {[1, 2, 3, 4, 5].map((star) => (
        <button
          key={star}
          type="button"
          disabled={!interactive}
          onClick={() => onRate?.(star)}
          onMouseEnter={() => interactive && setHover(star)}
          onMouseLeave={() => interactive && setHover(0)}
          className={interactive ? "cursor-pointer" : "cursor-default"}
        >
          <Star
            className={`h-5 w-5 transition-colors ${
              star <= (hover || rating)
                ? "fill-[var(--mopo-accent)] text-[var(--mopo-accent)]"
                : "text-[var(--mopo-muted)]/40"
            }`}
          />
        </button>
      ))}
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
  const [commentText, setCommentText] = useState("");

  const { data: movieData, isLoading } = useQuery({
    queryKey: ["movie", id],
    queryFn: () => api.get<ApiResponse<Movie>>(`/api/v1/movies/${id}`),
  });

  const { data: reviewsData, isLoading: reviewsLoading } = useQuery({
    queryKey: ["movie-reviews", id],
    queryFn: () =>
      api.get<ApiResponse<PagedResponse<Review>>>(`/api/v1/movies/${id}/reviews`, {
        params: { page: 0, size: 20 },
      }),
  });

  const { data: commentsData } = useQuery({
    queryKey: ["movie-comments", id],
    queryFn: () =>
      api.get<ApiResponse<Comment[]>>(`/api/v1/movies/${id}/comments`),
  });

  const { data: similarData } = useQuery({
    queryKey: ["similar-movies", id],
    queryFn: () =>
      api.get<ApiResponse<Movie[]>>(`/api/v1/movies/${id}/similar`),
  });

  const favoriteMutation = useMutation({
    mutationFn: () => api.post(`/api/v1/movies/${id}/favorite`),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["movie", id] }),
  });

  const watchlistMutation = useMutation({
    mutationFn: () => api.post(`/api/v1/movies/${id}/watchlist`),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["movie", id] }),
  });

  const reviewMutation = useMutation({
    mutationFn: () =>
      api.post(`/api/v1/movies/${id}/reviews`, {
        rating: reviewRating,
        reviewText,
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["movie-reviews", id] });
      setReviewRating(0);
      setReviewText("");
    },
  });

  const commentMutation = useMutation({
    mutationFn: () =>
      api.post(`/api/v1/movies/${id}/comments`, { content: commentText }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["movie-comments", id] });
      setCommentText("");
    },
  });

  const movie = movieData?.data;
  const reviews = reviewsData?.data?.items ?? [];
  const comments = commentsData?.data ?? [];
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
        <div className="relative h-[450px] md:h-[500px] overflow-hidden md:rounded-[var(--radius-xl)]">
          {(movie.bannerUrl || movie.posterUrl) ? (
            <img
              src={movie.bannerUrl || movie.posterUrl}
              alt={movie.title}
              className="h-full w-full object-cover blur-sm scale-110"
            />
          ) : (
            <div className="h-full w-full bg-gradient-to-br from-[var(--mopo-primary)]/30 to-[var(--mopo-bg-start)]" />
          )}
          <div className="absolute inset-0 bg-gradient-to-t from-[var(--mopo-bg-start)] via-black/60 to-black/30" />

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
                  {movie.title}
                </h1>
                <div className="flex flex-wrap gap-3 mt-3">
                  {movie.tmdbRating && (
                    <div className="flex items-center gap-1 text-[var(--mopo-accent)]">
                      <Star className="h-4 w-4 fill-current" />
                      <span className="font-bold">{movie.tmdbRating.toFixed(1)}</span>
                      {movie.tmdbVoteCount && (
                        <span className="text-white/50 text-xs">({movie.tmdbVoteCount.toLocaleString()})</span>
                      )}
                    </div>
                  )}
                  {movie.runtimeMinutes && (
                    <div className="flex items-center gap-1 text-white/70 text-sm">
                      <Clock className="h-4 w-4" /> {movie.runtimeMinutes} min
                    </div>
                  )}
                  {movie.releaseDate && (
                    <div className="flex items-center gap-1 text-white/70 text-sm">
                      <Calendar className="h-4 w-4" /> {movie.releaseDate.slice(0, 4)}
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
                    onClick={() => watchlistMutation.mutate()}
                    variant={movie.isInWatchlist ? "default" : "secondary"}
                    loading={watchlistMutation.isPending}
                  >
                    <Bookmark className="h-4 w-4" />
                    {movie.isInWatchlist ? "In Watchlist" : "Add to Watchlist"}
                  </Button>
                  <Button
                    onClick={() => favoriteMutation.mutate()}
                    variant={movie.isFavorited ? "default" : "secondary"}
                    loading={favoriteMutation.isPending}
                  >
                    <Heart className={`h-4 w-4 ${movie.isFavorited ? "fill-current" : ""}`} />
                    {movie.isFavorited ? "Favorited" : "Favorite"}
                  </Button>
                  <Button variant="ghost" size="icon">
                    <Share2 className="h-4 w-4" />
                  </Button>
                </div>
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

      {/* Trailer */}
      {movie.trailerUrl && (
        <motion.div initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: 0.2 }}>
          <h2 className="text-xl font-bold mb-4 flex items-center gap-2">
            <Play className="h-5 w-5 text-[var(--mopo-primary)]" /> Trailer
          </h2>
          <div className="relative aspect-video rounded-[var(--radius-xl)] overflow-hidden border border-[var(--mopo-border)]">
            <iframe
              src={movie.trailerUrl.replace("watch?v=", "embed/")}
              title={`${movie.title} Trailer`}
              className="h-full w-full"
              allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture"
              allowFullScreen
            />
          </div>
        </motion.div>
      )}

      {/* Cast */}
      {castList.length > 0 && (
        <motion.div initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: 0.3 }}>
          <h2 className="text-xl font-bold mb-4">Cast</h2>
          <div className="flex gap-4 overflow-x-auto pb-2">
            {castList.map((actor) => (
              <div key={actor} className="flex-shrink-0 text-center">
                <Avatar name={actor} size="lg" />
                <p className="mt-2 text-sm font-medium w-16 truncate">{actor}</p>
              </div>
            ))}
          </div>
        </motion.div>
      )}

      {/* Reviews */}
      <motion.div initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: 0.4 }}>
        <Card>
          <CardHeader>
            <CardTitle className="flex items-center gap-2">
              <Star className="h-5 w-5 text-[var(--mopo-accent)]" /> Reviews
            </CardTitle>
          </CardHeader>
          <CardContent className="space-y-6">
            {/* Write Review */}
            <div className="rounded-[var(--radius-md)] border border-[var(--mopo-border)] p-4 bg-[var(--mopo-input-bg)]/30">
              <h3 className="text-sm font-semibold mb-3">Write a Review</h3>
              <StarRating rating={reviewRating} onRate={setReviewRating} interactive />
              <textarea
                placeholder="Share your thoughts..."
                value={reviewText}
                onChange={(e) => setReviewText(e.target.value)}
                className="mt-3 w-full rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] p-3 text-sm text-[var(--mopo-text-primary)] placeholder:text-[var(--mopo-muted)] focus:outline-none focus:ring-2 focus:ring-[var(--mopo-primary)]/20 min-h-[80px] resize-none"
              />
              <div className="mt-2 flex justify-end">
                <Button
                  size="sm"
                  onClick={() => reviewMutation.mutate()}
                  disabled={!reviewRating || !reviewText.trim()}
                  loading={reviewMutation.isPending}
                >
                  <Send className="h-3 w-3" /> Submit
                </Button>
              </div>
            </div>

            {/* Review List */}
            {reviewsLoading ? (
              <div className="space-y-4">
                {Array.from({ length: 3 }).map((_, i) => (
                  <Skeleton key={i} className="h-24 w-full" />
                ))}
              </div>
            ) : reviews.length === 0 ? (
              <p className="text-center py-6 text-[var(--mopo-muted)]">No reviews yet. Be the first!</p>
            ) : (
              <div className="space-y-4">
                {reviews.map((review) => (
                  <motion.div
                    key={review.id}
                    initial={{ opacity: 0 }}
                    animate={{ opacity: 1 }}
                    className="rounded-[var(--radius-md)] border border-[var(--mopo-border)] p-4"
                  >
                    <div className="flex items-center gap-3 mb-2">
                      <Avatar name={review.userName} size="sm" />
                      <div className="flex-1">
                        <p className="text-sm font-semibold">{review.userName}</p>
                        <p className="text-xs text-[var(--mopo-muted)]">
                          {new Date(review.createdAt).toLocaleDateString()}
                        </p>
                      </div>
                      <StarRating rating={review.rating} />
                    </div>
                    <p className="text-sm text-[var(--mopo-text-secondary)]">{review.reviewText}</p>
                  </motion.div>
                ))}
              </div>
            )}
          </CardContent>
        </Card>
      </motion.div>

      {/* Comments */}
      <motion.div initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: 0.5 }}>
        <Card>
          <CardHeader>
            <CardTitle className="flex items-center gap-2">
              <MessageCircle className="h-5 w-5 text-[var(--mopo-primary)]" /> Comments
            </CardTitle>
          </CardHeader>
          <CardContent className="space-y-4">
            <div className="flex gap-3">
              <Avatar name={user?.name ?? "User"} size="sm" />
              <div className="flex-1 flex gap-2">
                <Input
                  placeholder="Add a comment..."
                  value={commentText}
                  onChange={(e) => setCommentText(e.target.value)}
                  onKeyDown={(e) => {
                    if (e.key === "Enter" && commentText.trim()) commentMutation.mutate();
                  }}
                />
                <Button
                  size="icon"
                  onClick={() => commentMutation.mutate()}
                  disabled={!commentText.trim()}
                  loading={commentMutation.isPending}
                >
                  <Send className="h-4 w-4" />
                </Button>
              </div>
            </div>
            {comments.length === 0 ? (
              <p className="text-center py-6 text-[var(--mopo-muted)]">No comments yet</p>
            ) : (
              comments.map((comment) => (
                <div key={comment.id} className="flex gap-3">
                  <Avatar name={comment.userName} size="sm" />
                  <div className="flex-1">
                    <div className="flex items-center gap-2">
                      <span className="text-sm font-semibold">{comment.userName}</span>
                      <span className="text-xs text-[var(--mopo-muted)]">
                        {new Date(comment.createdAt).toLocaleDateString()}
                      </span>
                    </div>
                    <p className="text-sm text-[var(--mopo-text-secondary)] mt-0.5">{comment.content}</p>
                    <button className="flex items-center gap-1 mt-1 text-xs text-[var(--mopo-muted)] hover:text-[var(--mopo-primary)] transition-colors">
                      <ThumbsUp className="h-3 w-3" /> {comment.likeCount}
                    </button>
                  </div>
                </div>
              ))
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
              <Link key={m.id} href={`/movies/${m.id}`} className="flex-shrink-0 w-[140px] group">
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
