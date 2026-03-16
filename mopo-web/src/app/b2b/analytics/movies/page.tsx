"use client";

import { useState } from "react";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { motion, AnimatePresence } from "framer-motion";
import {
  Search, Film, Plus, Check, Star, Calendar, Clock, Loader2,
} from "lucide-react";
import { api } from "@/lib/api";
import type { ApiResponse, Movie } from "@/lib/types";
import { Card } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Skeleton } from "@/components/ui/skeleton";
import { EmptyState } from "@/components/ui/empty-state";

const container = { hidden: { opacity: 0 }, show: { opacity: 1, transition: { staggerChildren: 0.05 } } };
const item = { hidden: { opacity: 0, scale: 0.95 }, show: { opacity: 1, scale: 1 } };

export default function MovieSearchPage() {
  const [query, setQuery] = useState("");
  const [searchTerm, setSearchTerm] = useState("");
  const queryClient = useQueryClient();

  const { data: searchData, isLoading: searching } = useQuery({
    queryKey: ["movie-search", searchTerm],
    queryFn: () => api.get<ApiResponse<any[]>>("/api/v1/analytics/movies/search", { params: { query: searchTerm } }),
    enabled: searchTerm.length > 0,
  });

  const { data: importedData, isLoading: loadingImported } = useQuery({
    queryKey: ["imported-movies"],
    queryFn: () => api.get<ApiResponse<Movie[]>>("/api/v1/analytics/movies/search", { params: { query: "" } }),
  });

  const importMutation = useMutation({
    mutationFn: (tmdbId: number) => api.post<ApiResponse<any>>("/api/v1/analytics/movies/import", { tmdbId }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["imported-movies"] });
      queryClient.invalidateQueries({ queryKey: ["movie-search"] });
    },
  });

  const handleSearch = (e: React.FormEvent) => {
    e.preventDefault();
    setSearchTerm(query);
  };

  const searchResults = searchData?.data ?? [];
  const importedMovies = importedData?.data ?? [];

  return (
    <motion.div variants={container} initial="hidden" animate="show" className="space-y-8">
      <motion.div variants={item}>
        <h1 className="text-3xl font-extrabold tracking-tight">
          <Search className="mr-2 inline h-8 w-8 text-[var(--mopo-accent)]" />
          Movie Search &amp; Import
        </h1>
        <p className="mt-1 text-[var(--mopo-text-secondary)]">Search TMDB and import movies to start tracking analytics.</p>
      </motion.div>

      {/* Search Bar */}
      <motion.div variants={item}>
        <form onSubmit={handleSearch} className="flex gap-3">
          <div className="relative flex-1">
            <Search className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-[var(--mopo-muted)]" />
            <Input
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Search movies by title..."
              className="pl-10"
            />
          </div>
          <Button type="submit" loading={searching}>Search</Button>
        </form>
      </motion.div>

      {/* Search Results */}
      {searchTerm && (
        <motion.div variants={item}>
          <h2 className="mb-4 text-lg font-bold text-[var(--mopo-text-primary)]">
            Search Results
            {searchResults.length > 0 && (
              <span className="ml-2 text-sm font-normal text-[var(--mopo-muted)]">({searchResults.length} found)</span>
            )}
          </h2>
          {searching ? (
            <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
              {Array.from({ length: 8 }).map((_, i) => (
                <Skeleton key={i} className="h-80 rounded-[var(--radius-lg)]" />
              ))}
            </div>
          ) : searchResults.length === 0 ? (
            <EmptyState icon={Film} title="No results found" description={`No movies matching "${searchTerm}". Try a different search term.`} />
          ) : (
            <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
              <AnimatePresence>
                {searchResults.map((movie: any) => (
                  <motion.div
                    key={movie.tmdbId ?? movie.id}
                    initial={{ opacity: 0, y: 10 }}
                    animate={{ opacity: 1, y: 0 }}
                    exit={{ opacity: 0, y: -10 }}
                  >
                    <Card className="group overflow-hidden">
                      <div className="relative aspect-[2/3] bg-[var(--mopo-input-bg)]">
                        {movie.posterUrl ?? movie.poster_path ? (
                          <img
                            src={movie.posterUrl ?? `https://image.tmdb.org/t/p/w500${movie.poster_path}`}
                            alt={movie.title}
                            className="h-full w-full object-cover transition-transform duration-300 group-hover:scale-105"
                          />
                        ) : (
                          <div className="flex h-full items-center justify-center">
                            <Film className="h-16 w-16 text-[var(--mopo-muted)] opacity-30" />
                          </div>
                        )}
                        {movie.vote_average > 0 && (
                          <div className="absolute top-2 right-2 flex items-center gap-1 rounded-full bg-black/70 px-2 py-1 text-xs font-bold text-[var(--mopo-accent)]">
                            <Star className="h-3 w-3" />
                            {movie.vote_average?.toFixed(1)}
                          </div>
                        )}
                      </div>
                      <div className="p-4 space-y-2">
                        <h3 className="text-sm font-bold text-[var(--mopo-text-primary)] truncate">{movie.title}</h3>
                        <div className="flex items-center gap-2 text-xs text-[var(--mopo-muted)]">
                          {movie.release_date && (
                            <span className="flex items-center gap-1"><Calendar className="h-3 w-3" />{movie.release_date?.slice(0, 4)}</span>
                          )}
                          {movie.genre && <Badge variant="secondary" className="text-[10px]">{movie.genre}</Badge>}
                        </div>
                        <p className="text-xs text-[var(--mopo-text-secondary)] line-clamp-2">{movie.overview ?? movie.description}</p>
                        <Button
                          size="sm"
                          className="w-full mt-2"
                          variant={movie.imported ? "secondary" : "default"}
                          disabled={movie.imported}
                          loading={importMutation.isPending && importMutation.variables === (movie.tmdbId ?? movie.id)}
                          onClick={() => importMutation.mutate(movie.tmdbId ?? movie.id)}
                        >
                          {movie.imported ? <><Check className="h-3 w-3" /> Imported</> : <><Plus className="h-3 w-3" /> Import</>}
                        </Button>
                      </div>
                    </Card>
                  </motion.div>
                ))}
              </AnimatePresence>
            </div>
          )}
        </motion.div>
      )}

      {/* Already Imported Movies */}
      <motion.div variants={item}>
        <h2 className="mb-4 text-lg font-bold text-[var(--mopo-text-primary)]">Imported Movies</h2>
        {loadingImported ? (
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            {Array.from({ length: 4 }).map((_, i) => <Skeleton key={i} className="h-24 rounded-[var(--radius-lg)]" />)}
          </div>
        ) : importedMovies.length === 0 ? (
          <p className="text-sm text-[var(--mopo-muted)] py-6 text-center">No movies imported yet. Search above to get started.</p>
        ) : (
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
            {importedMovies.map((movie) => (
              <div
                key={movie.id}
                className="flex items-center gap-3 rounded-[var(--radius-md)] border border-[var(--mopo-border)]/50 p-3 transition-colors hover:bg-white/5"
              >
                {movie.posterUrl ? (
                  <img src={movie.posterUrl} alt={movie.title} className="h-14 w-10 rounded object-cover shrink-0" />
                ) : (
                  <div className="flex h-14 w-10 shrink-0 items-center justify-center rounded bg-[var(--mopo-input-bg)]">
                    <Film className="h-5 w-5 text-[var(--mopo-muted)]" />
                  </div>
                )}
                <div className="min-w-0 flex-1">
                  <p className="text-sm font-medium text-[var(--mopo-text-primary)] truncate">{movie.title}</p>
                  <p className="text-xs text-[var(--mopo-muted)]">{movie.genre ?? movie.releaseDate ?? ""}</p>
                </div>
                <Badge variant="success" className="shrink-0"><Check className="h-3 w-3" /></Badge>
              </div>
            ))}
          </div>
        )}
      </motion.div>
    </motion.div>
  );
}
