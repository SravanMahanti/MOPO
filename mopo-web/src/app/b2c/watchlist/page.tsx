"use client";

import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { motion, AnimatePresence } from "framer-motion";
import { Bookmark, Film, Star, X, SlidersHorizontal } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { api } from "@/lib/api";
import type { ApiResponse, Movie } from "@/lib/types";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Skeleton } from "@/components/ui/skeleton";
import { EmptyState } from "@/components/ui/empty-state";

const SORT_OPTIONS = [
  { value: "added", label: "Recently Added" },
  { value: "title", label: "Title A-Z" },
  { value: "rating", label: "Highest Rated" },
];

export default function WatchlistPage() {
  const queryClient = useQueryClient();
  const [sortBy, setSortBy] = useState("added");

  const { data, isLoading, isError, refetch } = useQuery({
    queryKey: ["watchlist"],
    queryFn: () => api.get<ApiResponse<Movie[]>>("/api/v1/social/watchlist"),
  });

  // NB-6: there is no DELETE watchlist endpoint — the toggle POST under
  // /api/v1/social removes it (the item is saved on this page, so toggling
  // takes it off). The old DELETE /api/v1/movies/{id}/watchlist path is
  // unmapped and 404d silently.
  const [removeError, setRemoveError] = useState<string | null>(null);
  const removeMutation = useMutation({
    mutationFn: (movieId: number) => api.post(`/api/v1/social/movies/${movieId}/watchlist`),
    onSuccess: () => {
      setRemoveError(null);
      queryClient.invalidateQueries({ queryKey: ["watchlist"] });
    },
    onError: (e: Error) =>
      setRemoveError(e.message || "Could not remove that movie. Please try again."),
  });

  let movies = data?.data ?? [];

  if (sortBy === "title") {
    movies = [...movies].sort((a, b) => a.title.localeCompare(b.title));
  } else if (sortBy === "rating") {
    movies = [...movies].sort((a, b) => (b.tmdbRating ?? 0) - (a.tmdbRating ?? 0));
  }

  return (
    <motion.div initial={{ opacity: 0 }} animate={{ opacity: 1 }} className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div>
          <h1 className="text-2xl md:text-3xl font-extrabold flex items-center gap-3">
            <Bookmark className="h-7 w-7 text-[var(--mopo-primary)]" />
            My Watchlist
          </h1>
          <p className="text-[var(--mopo-text-secondary)] mt-1">
            {movies.length} {movies.length === 1 ? "movie" : "movies"} saved
          </p>
        </div>
        <div className="flex items-center gap-2">
          <SlidersHorizontal className="h-4 w-4 text-[var(--mopo-muted)]" />
          <select
            value={sortBy}
            onChange={(e) => setSortBy(e.target.value)}
            className="h-10 rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] px-3 text-sm text-[var(--mopo-text-primary)] focus:outline-none focus:ring-2 focus:ring-[var(--mopo-primary)]/20"
          >
            {SORT_OPTIONS.map((opt) => (
              <option key={opt.value} value={opt.value}>{opt.label}</option>
            ))}
          </select>
        </div>
      </div>

      {removeError && (
        <p className="rounded-[var(--radius-md)] border border-red-500/30 bg-red-500/5 px-3 py-2 text-sm text-red-300">
          {removeError}
        </p>
      )}

      {isLoading ? (
        <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6 gap-4">
          {Array.from({ length: 8 }).map((_, i) => (
            <div key={i}>
              <Skeleton className="aspect-[2/3] w-full rounded-[var(--radius-lg)]" />
              <Skeleton className="mt-2 h-4 w-3/4" />
            </div>
          ))}
        </div>
      ) : isError ? (
        // BR-17 class: a failed fetch must not render as "Your watchlist is empty".
        <EmptyState
          icon={Bookmark}
          title="Couldn't load your watchlist"
          description="Something went wrong loading your list. Your saved movies are still there — try again."
          action={{ label: "Try again", onClick: () => refetch() }}
        />
      ) : movies.length === 0 ? (
        <EmptyState
          icon={Bookmark}
          title="Your watchlist is empty"
          description="Browse movies and add them to your watchlist to keep track of what you want to watch."
          action={{ label: "Discover Movies", onClick: () => window.location.href = "/b2c/discover" }}
        />
      ) : (
        <AnimatePresence>
          <motion.div
            className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6 gap-4"
            initial="hidden"
            animate="show"
            variants={{ hidden: { opacity: 0 }, show: { opacity: 1, transition: { staggerChildren: 0.04 } } }}
          >
            {movies.map((movie) => (
              <motion.div
                key={movie.id}
                layout
                initial={{ opacity: 0, scale: 0.9 }}
                animate={{ opacity: 1, scale: 1 }}
                exit={{ opacity: 0, scale: 0.9 }}
                className="group relative"
              >
                <Link href={`/b2c/movies/${movie.id}`}>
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
                    <div className="absolute inset-0 bg-gradient-to-t from-black/60 to-transparent opacity-0 group-hover:opacity-100 transition-opacity" />
                    {movie.tmdbRating ? (
                      <div className="absolute top-2 left-2">
                        <Badge variant="accent" className="text-[10px]">
                          <Star className="mr-0.5 h-3 w-3" /> {movie.tmdbRating.toFixed(1)}
                        </Badge>
                      </div>
                    ) : null}
                  </div>
                </Link>
                <button
                  onClick={() => removeMutation.mutate(movie.id)}
                  className="absolute top-2 right-2 rounded-full bg-black/60 p-1.5 text-white/70 opacity-0 group-hover:opacity-100 transition-opacity hover:bg-red-600 hover:text-white"
                  title="Remove from watchlist"
                >
                  <X className="h-3.5 w-3.5" />
                </button>
                <p className="mt-2 text-sm font-semibold truncate">{movie.title}</p>
                <p className="text-xs text-[var(--mopo-muted)]">
                  {movie.releaseDate?.slice(0, 4)} {movie.genre && `· ${movie.genre.split(",")[0]}`}
                </p>
              </motion.div>
            ))}
          </motion.div>
        </AnimatePresence>
      )}
    </motion.div>
  );
}
