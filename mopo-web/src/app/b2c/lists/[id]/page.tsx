"use client";

import { useState } from "react";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { useParams, useRouter } from "next/navigation";
import Link from "next/link";
import { motion } from "framer-motion";
import {
  Heart, Share2, Edit2, Trash2, Plus, Film, User, Eye,
  GripVertical, X, Check
} from "lucide-react";
import { api, publicGet } from "@/lib/api";
import type { ApiResponse, Movie, PagedResponse } from "@/lib/types";
import { useAuthStore } from "@/stores/auth-store";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Skeleton } from "@/components/ui/skeleton";
import { cn } from "@/lib/utils";

interface ListMovie {
  id: number;
  movieId: number;
  movieTitle: string;
  posterUrl?: string;
  year?: number;
  note?: string;
  position: number;
}

interface ListDetail {
  id: number;
  title: string;
  description?: string;
  coverImageUrl?: string;
  authorName: string;
  authorId: number;
  movieCount: number;
  likeCount: number;
  viewCount: number;
  isPublic: boolean;
  likedByCurrentUser?: boolean;
  createdAt?: string;
  // BU-10: the backend sends `items` (MovieListItemDto), not `movies` —
  // reading `movies` always yielded undefined, so the page showed every
  // list as empty and isOwner never matched.
  items: ListMovie[];
}

const container = {
  hidden: { opacity: 0 },
  show: {
    opacity: 1,
    transition: { staggerChildren: 0.05 },
  },
};

const item = {
  hidden: { opacity: 0, y: 10 },
  show: { opacity: 1, y: 0 },
};

export default function ListDetailPage() {
  const { id } = useParams<{ id: string }>();
  const router = useRouter();
  // N5: gate ownership on `hydrated` — before hydration finishes the
  // session is unknown, and isOwner must not read as false (which hides
  // Add Movies / Edit / Delete for the owner on every reload until
  // /auth/me returns).
  const user = useAuthStore((s) => s.user);
  const hydrated = useAuthStore((s) => s.hydrated);
  const queryClient = useQueryClient();
  const [isEditingTitle, setIsEditingTitle] = useState(false);
  const [editTitle, setEditTitle] = useState("");
  const [editDesc, setEditDesc] = useState("");
  const [draggingId, setDraggingId] = useState<number | null>(null);
  // BR-10 — the Share button had no onClick at all. It now copies the
  // list's URL to the clipboard (same pattern as the campaign page's
  // copy-link button) and shows "Copied!" for 2s as feedback.
  const [copied, setCopied] = useState(false);
  // BU-10 — add-movie picker state.
  const [showAddMovies, setShowAddMovies] = useState(false);
  const [addSearch, setAddSearch] = useState("");
  const [addError, setAddError] = useState<string | null>(null);

  const { data, isLoading } = useQuery({
    queryKey: ["list-detail", id],
    queryFn: () => api.get<ApiResponse<ListDetail>>(`/api/v1/lists/${id}`),
  });

  const list = data?.data;
  const isOwner = hydrated && user != null && list != null && user.id === list.authorId;

  // Like mutation
  const likeMutation = useMutation({
    mutationFn: () => api.post(`/api/v1/lists/${id}/like`, {}),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["list-detail", id] }),
  });

  // Delete list
  const deleteMutation = useMutation({
    mutationFn: () => api.delete(`/api/v1/lists/${id}`),
    onSuccess: () => router.push("/b2c/lists"),
  });

  // Update list
  const updateMutation = useMutation({
    mutationFn: () =>
      api.put(`/api/v1/lists/${id}`, {
        title: editTitle || list?.title,
        description: editDesc || list?.description,
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["list-detail", id] });
      setIsEditingTitle(false);
    },
  });

  // Remove movie — backend route is DELETE /lists/{id}/items/{movieId}.
  const removeMutation = useMutation({
    mutationFn: (movieId: number) =>
      api.delete(`/api/v1/lists/${id}/items/${movieId}`),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["list-detail", id] }),
  });

  // BU-10 — add a movie: POST /lists/{id}/items { movieId } (the endpoint
  // works; the UI just never called it). Search is the public movie search.
  const { data: addSearchData, isLoading: addSearchLoading } = useQuery({
    queryKey: ["list-add-search", addSearch],
    queryFn: () =>
      publicGet<ApiResponse<PagedResponse<Movie>>>("/api/v1/movies", {
        q: addSearch.trim(),
        page: 0,
        size: 8,
        sort: "popular",
      }),
    enabled: showAddMovies && addSearch.trim().length > 0,
  });
  const addSearchResults = addSearchData?.data?.items ?? [];
  const inListMovieIds = new Set((list?.items ?? []).map((m) => m.movieId));

  const addMovieMutation = useMutation({
    mutationFn: (movieId: number) =>
      api.post(`/api/v1/lists/${id}/items`, { movieId }),
    onSuccess: () => {
      setAddError(null);
      queryClient.invalidateQueries({ queryKey: ["list-detail", id] });
    },
    onError: (e: Error) => setAddError(e.message || "Could not add that movie."),
  });

  // BR-11 — reorder endpoint exists now (PUT /lists/{id}/reorder, added
  // in the same fix round), so drag-and-drop is wired: dropping a row
  // onto another row moves the dragged movie to that position and
  // persists the new order via the positions map.
  const handleDrop = (targetId: number) => {
    if (!isOwner || draggingId === null || draggingId === targetId || !list?.items) return;
    const items = [...list.items];
    const from = items.findIndex((m) => m.id === draggingId);
    const to = items.findIndex((m) => m.id === targetId);
    if (from === -1 || to === -1) return;
    const [moved] = items.splice(from, 1);
    items.splice(to, 0, moved);
    const positions: Record<number, number> = {};
    items.forEach((m, i) => {
      positions[m.movieId] = i + 1;
    });
    reorderMutation.mutate(positions);
  };

  // Reorder movies
  const reorderMutation = useMutation({
    mutationFn: (positions: Record<number, number>) =>
      api.put(`/api/v1/lists/${id}/reorder`, { positions }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["list-detail", id] }),
  });

  if (isLoading) {
    return (
      <div className="space-y-6">
        <Skeleton className="h-40 w-full rounded-lg" />
        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-6">
          {[1, 2, 3].map((i) => (
            <Skeleton key={i} className="aspect-[2/3] rounded-lg" />
          ))}
        </div>
      </div>
    );
  }

  // No error branch here before meant a failed fetch (e.g. an anonymous
  // visitor, since lists need an account) showed skeletons forever.
  if (!list) {
    return (
      <div className="flex flex-col items-center justify-center py-24 text-center">
        <Film className="h-16 w-16 text-[var(--mopo-muted)] mb-4" />
        <h2 className="text-xl font-bold">List not available</h2>
        <p className="mt-2 text-[var(--mopo-text-secondary)]">
          {user
            ? "This list couldn't be loaded. It may have been deleted."
            : "Lists belong to an account — sign in to view this list."}
        </p>
        {!user && (
          <Link
            href="/auth/login"
            className="mt-4 inline-flex h-10 items-center rounded-full bg-[var(--mopo-primary)] px-5 text-sm font-semibold text-white"
          >
            Sign in
          </Link>
        )}
      </div>
    );
  }

  return (
    <motion.div
      initial={{ opacity: 0 }}
      animate={{ opacity: 1 }}
      className="space-y-8 pb-12"
    >
      {/* Header with Cover */}
      <motion.div
        initial={{ opacity: 0, y: 20 }}
        animate={{ opacity: 1, y: 0 }}
      >
        <div className="relative h-48 md:h-64 rounded-xl overflow-hidden bg-gradient-to-br from-[var(--mopo-primary)]/20 to-[var(--mopo-accent)]/20 flex items-center justify-center border border-[var(--mopo-border)]">
          {list.coverImageUrl ? (
            <img
              src={list.coverImageUrl}
              alt={list.title}
              className="w-full h-full object-cover"
            />
          ) : (
            <Film className="h-16 w-16 text-[var(--mopo-muted)]/50" />
          )}
          <div className="absolute inset-0 bg-gradient-to-t from-black/80 to-transparent" />
        </div>

        {/* Title & Meta */}
        <div className="mt-6 space-y-4">
          {isEditingTitle && isOwner ? (
            <div className="space-y-3">
              <Input
                value={editTitle}
                onChange={(e) => setEditTitle(e.target.value)}
                placeholder={list.title}
                className="text-2xl font-bold h-auto py-2"
                autoFocus
              />
              <textarea
                value={editDesc}
                onChange={(e) => setEditDesc(e.target.value)}
                placeholder={list.description || "Add a description"}
                className="w-full rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] p-3 text-sm text-[var(--mopo-text-secondary)] placeholder:text-[var(--mopo-muted)] focus:outline-none focus:ring-1 focus:ring-[var(--mopo-primary)] resize-none h-24"
              />
              <div className="flex gap-2">
                <Button
                  onClick={() => updateMutation.mutate()}
                  loading={updateMutation.isPending}
                  size="sm"
                  className="gap-2"
                >
                  <Check className="h-4 w-4" />
                  Save
                </Button>
                <Button
                  onClick={() => setIsEditingTitle(false)}
                  variant="ghost"
                  size="sm"
                >
                  Cancel
                </Button>
              </div>
            </div>
          ) : (
            <>
              <div className="flex items-start justify-between gap-4">
                <div>
                  <h1 className="text-3xl md:text-4xl font-bold text-white">
                    {list.title}
                  </h1>
                  {list.description && (
                    <p className="mt-2 text-[var(--mopo-text-secondary)]">
                      {list.description}
                    </p>
                  )}
                </div>
                {isOwner && (
                  <button
                    onClick={() => {
                      setEditTitle(list.title);
                      setEditDesc(list.description || "");
                      setIsEditingTitle(true);
                    }}
                    className="text-[var(--mopo-text-secondary)] hover:text-[var(--mopo-primary)] transition-colors p-2"
                  >
                    <Edit2 className="h-5 w-5" />
                  </button>
                )}
              </div>

              {/* Author & Stats */}
              <div className="flex flex-wrap items-center gap-4 text-sm">
                <div className="flex items-center gap-2 text-[var(--mopo-text-secondary)]">
                  <User className="h-4 w-4" />
                  <span>{list.authorName}</span>
                </div>
                <div className="flex items-center gap-2 text-[var(--mopo-text-secondary)]">
                  <Film className="h-4 w-4" />
                  {/* NB-5: the count and its label rendered as "1movies" —
                      build the whole string in one expression so the space
                      cannot be lost to JSX whitespace handling. */}
                  <span>{`${list.movieCount} ${list.movieCount === 1 ? "movie" : "movies"}`}</span>
                </div>
                <div className="flex items-center gap-2 text-[var(--mopo-text-secondary)]">
                  <Eye className="h-4 w-4" />
                  <span>{`${list.viewCount} ${list.viewCount === 1 ? "view" : "views"}`}</span>
                </div>
              </div>

              {/* Actions */}
              <div className="flex flex-wrap gap-2">
                <Button
                  onClick={() => likeMutation.mutate()}
                  variant={list.likedByCurrentUser ? "default" : "secondary"}
                  loading={likeMutation.isPending}
                  className="gap-2"
                >
                  <Heart
                    className={cn(
                      "h-4 w-4",
                      list.likedByCurrentUser && "fill-current"
                    )}
                  />
                  {list.likeCount}
                </Button>
                <Button
                  variant="secondary"
                  className="gap-2"
                  onClick={() => {
                    navigator.clipboard.writeText(window.location.href);
                    setCopied(true);
                    setTimeout(() => setCopied(false), 2000);
                  }}
                >
                  <Share2 className="h-4 w-4" />
                  {copied ? "Copied!" : "Share"}
                </Button>
                {isOwner && (
                  <Button
                    onClick={() => setShowAddMovies((v) => !v)}
                    className="gap-2"
                  >
                    <Plus className="h-4 w-4" />
                    {showAddMovies ? "Close" : "Add Movies"}
                  </Button>
                )}
                {isOwner && (
                  <Button
                    onClick={() => deleteMutation.mutate()}
                    variant="ghost"
                    className="text-red-400 hover:text-red-500 hover:bg-red-500/10 gap-2"
                    loading={deleteMutation.isPending}
                  >
                    <Trash2 className="h-4 w-4" />
                    Delete
                  </Button>
                )}
              </div>
            </>
          )}
        </div>
      </motion.div>

      {/* BU-10 — Add-movie picker (owner only). Search the public movie
          catalogue and POST each pick to /lists/{id}/items. */}
      {isOwner && showAddMovies && (
        <Card className="border-[var(--mopo-border)]">
          <CardHeader>
            <CardTitle className="flex items-center gap-2 text-base">
              <Plus className="h-5 w-5 text-[var(--mopo-primary)]" /> Add Movies
            </CardTitle>
          </CardHeader>
          <CardContent className="space-y-3">
            <Input
              placeholder="Search movies to add..."
              value={addSearch}
              onChange={(e) => setAddSearch(e.target.value)}
              autoFocus
            />
            {addSearch.trim().length === 0 && (
              <p className="text-sm text-[var(--mopo-muted)]">
                Type a movie title above to search.
              </p>
            )}
            {addSearchLoading && (
              <p className="text-sm text-[var(--mopo-muted)]">Searching...</p>
            )}
            {!addSearchLoading && addSearch.trim().length > 0 && addSearchResults.length === 0 && (
              <p className="text-sm text-[var(--mopo-muted)]">
                No movies found for &ldquo;{addSearch.trim()}&rdquo;.
              </p>
            )}
            {addSearchResults.map((movie) => {
              const alreadyAdded = inListMovieIds.has(movie.id);
              return (
                <div
                  key={movie.id}
                  className="flex items-center gap-3 rounded-lg border border-[var(--mopo-border)] p-2"
                >
                  <div className="h-14 w-10 flex-shrink-0 overflow-hidden rounded bg-[var(--mopo-input-bg)] flex items-center justify-center">
                    {movie.posterUrl ? (
                      <img src={movie.posterUrl} alt={movie.title} className="h-full w-full object-cover" />
                    ) : (
                      <Film className="h-4 w-4 text-[var(--mopo-muted)]" />
                    )}
                  </div>
                  <div className="flex-1 min-w-0">
                    <p className="truncate text-sm font-semibold text-white">{movie.title}</p>
                    {movie.releaseDate && (
                      <p className="text-xs text-[var(--mopo-text-secondary)]">
                        {movie.releaseDate.slice(0, 4)}
                      </p>
                    )}
                  </div>
                  <Button
                    size="sm"
                    disabled={alreadyAdded || addMovieMutation.isPending}
                    onClick={() => addMovieMutation.mutate(movie.id)}
                    className="gap-1"
                  >
                    {alreadyAdded ? (
                      <>
                        <Check className="h-4 w-4" /> Added
                      </>
                    ) : (
                      <>
                        <Plus className="h-4 w-4" /> Add
                      </>
                    )}
                  </Button>
                </div>
              );
            })}
            {addError && (
              <p className="rounded-[var(--radius-md)] border border-red-500/30 bg-red-500/5 px-3 py-2 text-sm text-red-300">
                {addError}
              </p>
            )}
          </CardContent>
        </Card>
      )}

      {/* Movies */}
      {list.items && list.items.length > 0 ? (
        <motion.div
          variants={container}
          initial="hidden"
          animate="show"
          className="space-y-3"
        >
          {list.items.map((movie, idx) => (
            <motion.div
              key={movie.id}
              variants={item}
              draggable={Boolean(isOwner)}
              onDragStart={() => isOwner && setDraggingId(movie.id)}
              onDragEnd={() => isOwner && setDraggingId(null)}
              onDragOver={(e) => {
                if (isOwner) e.preventDefault();
              }}
              onDrop={() => isOwner && handleDrop(movie.id)}
              className={cn(
                "group relative flex gap-4 p-4 rounded-lg border border-[var(--mopo-border)] hover:border-[var(--mopo-primary)]/50 transition-all",
                draggingId === movie.id && "opacity-50"
              )}
            >
              {/* Drag Handle */}
              {isOwner && (
                <div className="flex-shrink-0 flex items-center text-[var(--mopo-muted)] group-hover:text-[var(--mopo-primary)] transition-colors cursor-grab active:cursor-grabbing">
                  <GripVertical className="h-5 w-5" />
                </div>
              )}

              {/* Poster */}
              <div className="flex-shrink-0">
                <div className="w-16 h-24 rounded-lg overflow-hidden bg-[var(--mopo-input-bg)] flex items-center justify-center border border-[var(--mopo-border)]">
                  {movie.posterUrl ? (
                    <img
                      src={movie.posterUrl}
                      alt={movie.movieTitle}
                      className="w-full h-full object-cover"
                    />
                  ) : (
                    <Film className="h-6 w-6 text-[var(--mopo-muted)]" />
                  )}
                </div>
              </div>

              {/* Info */}
              <div className="flex-1 min-w-0">
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <h3 className="font-semibold text-white truncate">
                      {movie.movieTitle}
                    </h3>
                    {movie.year && (
                      <p className="text-xs text-[var(--mopo-text-secondary)] mt-1">
                        {movie.year}
                      </p>
                    )}
                  </div>
                  <span className="text-xs font-medium text-[var(--mopo-text-secondary)] flex-shrink-0">
                    #{idx + 1}
                  </span>
                </div>
                {movie.note && (
                  <p className="text-xs text-[var(--mopo-text-secondary)] mt-2 line-clamp-2">
                    {movie.note}
                  </p>
                )}
              </div>

              {/* Remove Button */}
              {isOwner && (
                <button
                  onClick={() => removeMutation.mutate(movie.movieId)}
                  className="flex-shrink-0 text-[var(--mopo-muted)] hover:text-red-400 transition-colors opacity-0 group-hover:opacity-100"
                >
                  <X className="h-4 w-4" />
                </button>
              )}
            </motion.div>
          ))}
        </motion.div>
      ) : (
        <Card className="border-[var(--mopo-border)]">
          <CardContent className="flex flex-col items-center justify-center py-12">
            <Film className="h-12 w-12 text-[var(--mopo-muted)]/30 mb-3" />
            <p className="text-[var(--mopo-text-secondary)]">
              {isOwner ? "Add movies to your list" : "This list is empty"}
            </p>
            {isOwner && (
              <Button className="mt-4 gap-2" onClick={() => setShowAddMovies(true)}>
                <Plus className="h-4 w-4" />
                Add Movies
              </Button>
            )}
          </CardContent>
        </Card>
      )}
    </motion.div>
  );
}
