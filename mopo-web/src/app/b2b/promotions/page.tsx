"use client";

import { useState } from "react";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { motion, AnimatePresence } from "framer-motion";
import {
  Megaphone, Plus, Edit, Trash2, Eye, X, Link2, Type,
  FileText, Image as ImageIcon, Film, Tag, Search,
} from "lucide-react";
import { api } from "@/lib/api";
import type { ApiResponse, Promotion } from "@/lib/types";
import { Card, CardHeader, CardTitle, CardContent } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Skeleton } from "@/components/ui/skeleton";
import { EmptyState } from "@/components/ui/empty-state";

const container = { hidden: { opacity: 0 }, show: { opacity: 1, transition: { staggerChildren: 0.06 } } };
const item = { hidden: { opacity: 0, y: 20 }, show: { opacity: 1, y: 0 } };

// Backend PromotionType enum — the backend rejects any other value (400).
const PROMOTION_TYPES = [
  "TRAILER", "TEASER", "INTERVIEW", "SONG", "BTS",
  "TV_APPEARANCE", "EVENT", "INSTAGRAM_POST", "INSTAGRAM_REEL", "ANNOUNCEMENT",
] as const;

interface PromoForm {
  title: string;
  description: string;
  imageUrl: string;
  videoUrl: string;
  movieId: number | null;
  movieTitle: string;
  type: string;
  published: boolean;
}

const emptyForm: PromoForm = {
  title: "", description: "", imageUrl: "", videoUrl: "",
  movieId: null, movieTitle: "", type: "", published: false,
};

export default function PromotionsPage() {
  const queryClient = useQueryClient();
  const [showModal, setShowModal] = useState(false);
  const [editingId, setEditingId] = useState<number | null>(null);
  const [form, setForm] = useState<PromoForm>(emptyForm);
  const [movieSearch, setMovieSearch] = useState("");
  const [formError, setFormError] = useState<string | null>(null);

  const { data, isLoading } = useQuery({
    queryKey: ["promotions"],
    queryFn: () => api.get<ApiResponse<Promotion[]>>("/api/v1/promotions"),
  });

  // Movie picker source — same endpoint the analytics pages use.
  const { data: movieResults } = useQuery({
    queryKey: ["promotion-movie-search", movieSearch],
    queryFn: () =>
      api.get<ApiResponse<any[]>>("/api/v1/analytics/movies/search", {
        params: { query: movieSearch },
      }),
    enabled: showModal,
  });

  // The backend accepts movieId/type/published on both create and update.
  // movieId/type are optional (omitted when unset); published is always
  // sent so un-publishing from the form actually sticks.
  const submitPayload = () => ({
    title: form.title,
    description: form.description,
    imageUrl: form.imageUrl,
    videoUrl: form.videoUrl,
    ...(form.movieId != null ? { movieId: form.movieId } : {}),
    ...(form.type ? { type: form.type } : {}),
    published: form.published,
  });

  const createMutation = useMutation({
    mutationFn: () => api.post<ApiResponse<Promotion>>("/api/v1/promotions", submitPayload()),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["promotions"] });
      closeModal();
    },
  });

  const updateMutation = useMutation({
    mutationFn: () => api.put<ApiResponse<Promotion>>(`/api/v1/promotions/${editingId}`, submitPayload()),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["promotions"] });
      closeModal();
    },
  });

  const deleteMutation = useMutation({
    mutationFn: (id: number) => api.delete(`/api/v1/promotions/${id}`),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["promotions"] }),
  });

  const promotions = data?.data ?? [];

  const openCreate = () => {
    setEditingId(null);
    setForm(emptyForm);
    setMovieSearch("");
    setFormError(null);
    setShowModal(true);
  };

  const openEdit = (p: Promotion) => {
    setEditingId(p.id);
    setForm({
      title: p.title,
      description: p.description ?? "",
      imageUrl: p.imageUrl ?? "",
      videoUrl: p.videoUrl ?? "",
      movieId: p.movieId ?? null,
      movieTitle: p.movieTitle ?? "",
      type: p.type ?? "",
      published: p.published ?? false,
    });
    setMovieSearch(p.movieTitle ?? "");
    setFormError(null);
    setShowModal(true);
  };

  const closeModal = () => {
    setShowModal(false);
    setEditingId(null);
    setForm(emptyForm);
    setMovieSearch("");
    setFormError(null);
  };

  // The backend rejects an empty description with 400, so block it here
  // instead of letting the submit fail after the round trip.
  const descriptionValid = form.description.trim().length > 0;
  const titleValid = form.title.trim().length > 0;

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!titleValid) {
      setFormError("A title is required.");
      return;
    }
    if (!descriptionValid) {
      setFormError("A description is required — the backend rejects an empty description.");
      return;
    }
    setFormError(null);
    if (editingId) updateMutation.mutate();
    else createMutation.mutate();
  };

  return (
    <motion.div variants={container} initial="hidden" animate="show" className="space-y-8">
      <motion.div variants={item} className="flex items-center justify-between">
        <div>
          <h1 className="text-3xl font-extrabold tracking-tight">
            <Megaphone className="mr-2 inline h-8 w-8 text-[var(--mopo-primary)]" />
            Promotions
          </h1>
          <p className="mt-1 text-[var(--mopo-text-secondary)]">Manage promotional content for your films.</p>
        </div>
        <Button onClick={openCreate}>
          <Plus className="h-4 w-4" />
          Create Promotion
        </Button>
      </motion.div>

      {isLoading ? (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {Array.from({ length: 6 }).map((_, i) => (
            <Skeleton key={i} className="h-60 rounded-[var(--radius-lg)]" />
          ))}
        </div>
      ) : promotions.length === 0 ? (
        <motion.div variants={item}>
          <EmptyState
            icon={Megaphone}
            title="No promotions yet"
            description="Create promotional content to market your films to Movie Lovers."
            action={{ label: "Create Promotion", onClick: openCreate }}
          />
        </motion.div>
      ) : (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {promotions.map((promo) => (
            <motion.div key={promo.id} variants={item}>
              <Card className="group overflow-hidden">
                {promo.imageUrl && (
                  <div className="aspect-video overflow-hidden bg-[var(--mopo-input-bg)]">
                    <img
                      src={promo.imageUrl}
                      alt={promo.title}
                      className="h-full w-full object-cover transition-transform duration-300 group-hover:scale-105"
                    />
                  </div>
                )}
                <div className="p-5 space-y-3 flex flex-col h-full">
                  <div className="flex items-start justify-between gap-3">
                    <h3 className="text-base font-bold text-[var(--mopo-text-primary)] line-clamp-1">{promo.title}</h3>
                    <div className="flex items-center gap-1 text-xs text-[var(--mopo-muted)] shrink-0 bg-white/5 rounded px-2 py-1">
                      <Eye className="h-3 w-3" />
                      {promo.viewCount.toLocaleString()}
                    </div>
                  </div>
                  {promo.description && (
                    <p className="text-sm text-[var(--mopo-text-secondary)] line-clamp-2">{promo.description}</p>
                  )}
                  <div className="flex flex-wrap items-center gap-2">
                    {promo.type && (
                      <Badge variant="accent" className="text-xs">{promo.type}</Badge>
                    )}
                    {promo.movieTitle && (
                      <span className="inline-flex items-center gap-1 text-xs text-[var(--mopo-muted)]">
                        <Film className="h-3 w-3" /> {promo.movieTitle}
                      </span>
                    )}
                    <Badge variant={promo.published ? "success" : "secondary"} className="text-xs">
                      {promo.published ? "Published" : "Draft"}
                    </Badge>
                  </div>
                  {promo.ownerName && (
                    <p className="text-xs text-[var(--mopo-muted)]">by {promo.ownerName}</p>
                  )}
                  <div className="flex flex-col gap-2 pt-3 mt-auto border-t border-[var(--mopo-border)]/50">
                    <Button size="sm" variant="secondary" onClick={() => openEdit(promo)} className="w-full justify-center">
                      <Edit className="h-3 w-3" /> Edit
                    </Button>
                    <Button
                      size="sm"
                      variant="destructive"
                      onClick={() => { if (confirm("Delete this promotion?")) deleteMutation.mutate(promo.id); }}
                      loading={deleteMutation.isPending && deleteMutation.variables === promo.id}
                      className="w-full justify-center"
                    >
                      <Trash2 className="h-3 w-3" /> Delete
                    </Button>
                  </div>
                </div>
              </Card>
            </motion.div>
          ))}
        </div>
      )}

      {/* Create/Edit Modal */}
      <AnimatePresence>
        {showModal && (
          <>
            <motion.div
              initial={{ opacity: 0 }}
              animate={{ opacity: 1 }}
              exit={{ opacity: 0 }}
              onClick={closeModal}
              className="fixed inset-0 z-50 bg-black/60"
            />
            <motion.div
              initial={{ opacity: 0, scale: 0.95, y: 20 }}
              animate={{ opacity: 1, scale: 1, y: 0 }}
              exit={{ opacity: 0, scale: 0.95, y: 20 }}
              className="fixed inset-x-4 top-1/2 z-50 mx-auto max-w-lg -translate-y-1/2 rounded-[var(--radius-lg)] border border-[var(--mopo-border)] bg-[var(--mopo-modal-bg)] shadow-2xl"
            >
              <div className="flex items-center justify-between border-b border-[var(--mopo-border)] p-5">
                <h2 className="text-lg font-bold text-[var(--mopo-text-primary)]">
                  {editingId ? "Edit Promotion" : "Create Promotion"}
                </h2>
                <button onClick={closeModal} className="text-[var(--mopo-muted)] hover:text-[var(--mopo-text-primary)] transition-colors">
                  <X className="h-5 w-5" />
                </button>
              </div>
              <form onSubmit={handleSubmit} className="p-6 space-y-5 max-h-[70vh] overflow-y-auto">
                <div className="space-y-2">
                  <label className="text-sm font-medium text-[var(--mopo-text-primary)] flex items-center gap-2">
                    <Type className="h-4 w-4 text-[var(--mopo-muted)]" /> Title
                  </label>
                  <Input value={form.title} onChange={(e) => setForm({ ...form, title: e.target.value })} placeholder="Promotion title" required />
                </div>
                <div className="space-y-2">
                  <label className="text-sm font-medium text-[var(--mopo-text-primary)] flex items-center gap-2">
                    <FileText className="h-4 w-4 text-[var(--mopo-muted)]" /> Description
                  </label>
                  <textarea
                    value={form.description}
                    onChange={(e) => setForm({ ...form, description: e.target.value })}
                    placeholder="Describe the promotion..."
                    rows={3}
                    required
                    className="flex w-full rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] px-4 py-2 text-sm text-[var(--mopo-text-primary)] placeholder:text-[var(--mopo-muted)] focus:border-[var(--mopo-primary)] focus:outline-none focus:ring-2 focus:ring-[var(--mopo-primary)]/20"
                  />
                  {!descriptionValid && form.description.length > 0 && (
                    <p className="text-xs text-red-400">Description can&apos;t be blank — the backend rejects an empty description.</p>
                  )}
                </div>
                {/* Movie picker — ties the promotion to a film (P3). */}
                <div className="space-y-2">
                  <label className="text-sm font-medium text-[var(--mopo-text-primary)] flex items-center gap-2">
                    <Film className="h-4 w-4 text-[var(--mopo-muted)]" /> Movie (optional)
                  </label>
                  <div className="relative">
                    <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-[var(--mopo-muted)]" />
                    <Input
                      value={movieSearch}
                      onChange={(e) => {
                        setMovieSearch(e.target.value);
                        // Typing a new search clears the previous pick.
                        if (form.movieId != null) setForm({ ...form, movieId: null, movieTitle: "" });
                      }}
                      placeholder="Search movies to link this promotion…"
                      className="pl-9"
                    />
                  </div>
                  {form.movieId != null && form.movieTitle && (
                    <p className="text-xs text-emerald-400">Linked to: {form.movieTitle}</p>
                  )}
                  {movieSearch.trim().length > 0 && (
                    <div className="max-h-40 overflow-y-auto rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)]">
                      {(movieResults?.data ?? []).slice(0, 8).map((m: any) => (
                        <button
                          key={m.id}
                          type="button"
                          onClick={() => {
                            setForm({ ...form, movieId: m.id, movieTitle: m.title });
                            setMovieSearch(m.title);
                          }}
                          className="flex w-full items-center gap-2 px-3 py-2 text-left text-sm text-[var(--mopo-text-primary)] hover:bg-white/5"
                        >
                          <Film className="h-4 w-4 shrink-0 text-[var(--mopo-muted)]" />
                          <span className="truncate">{m.title}</span>
                          {m.releaseDate && (
                            <span className="ml-auto shrink-0 text-xs text-[var(--mopo-muted)]">{m.releaseDate.slice(0, 4)}</span>
                          )}
                        </button>
                      ))}
                      {(movieResults?.data ?? []).length === 0 && (
                        <p className="px-3 py-2 text-sm text-[var(--mopo-muted)]">No movies match &ldquo;{movieSearch}&rdquo;.</p>
                      )}
                    </div>
                  )}
                </div>
                <div className="space-y-2">
                  <label className="text-sm font-medium text-[var(--mopo-text-primary)] flex items-center gap-2">
                    <Tag className="h-4 w-4 text-[var(--mopo-muted)]" /> Type (optional)
                  </label>
                  <select
                    value={form.type}
                    onChange={(e) => setForm({ ...form, type: e.target.value })}
                    className="flex h-10 w-full rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] px-4 text-sm text-[var(--mopo-text-primary)] focus:border-[var(--mopo-primary)] focus:outline-none"
                  >
                    <option value="">No type</option>
                    {PROMOTION_TYPES.map((t) => (
                      <option key={t} value={t}>{t.charAt(0) + t.slice(1).toLowerCase().replace(/_/g, " ")}</option>
                    ))}
                  </select>
                </div>
                <label className="flex cursor-pointer items-center gap-3 rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] px-4 py-3">
                  <input
                    type="checkbox"
                    checked={form.published}
                    onChange={(e) => setForm({ ...form, published: e.target.checked })}
                    className="h-4 w-4 accent-[var(--mopo-primary)]"
                  />
                  <span className="text-sm font-medium text-[var(--mopo-text-primary)]">
                    Published
                    <span className="block text-xs font-normal text-[var(--mopo-muted)]">
                      Published promotions appear on the public feed; drafts stay hidden.
                    </span>
                  </span>
                </label>
                <div className="space-y-2">
                  <label className="text-sm font-medium text-[var(--mopo-text-primary)] flex items-center gap-2">
                    <ImageIcon className="h-4 w-4 text-[var(--mopo-muted)]" /> Image URL
                  </label>
                  <Input value={form.imageUrl} onChange={(e) => setForm({ ...form, imageUrl: e.target.value })} placeholder="https://example.com/image.jpg" />
                </div>
                <div className="space-y-2">
                  <label className="text-sm font-medium text-[var(--mopo-text-primary)] flex items-center gap-2">
                    <Link2 className="h-4 w-4 text-[var(--mopo-muted)]" /> Video URL
                  </label>
                  <Input value={form.videoUrl} onChange={(e) => setForm({ ...form, videoUrl: e.target.value })} placeholder="https://example.com/video.mp4" />
                </div>
                {formError && (
                  <div className="rounded-lg border border-red-500/30 bg-red-500/10 p-3">
                    <p className="text-sm text-red-400">{formError}</p>
                  </div>
                )}
                {(createMutation.isError || updateMutation.isError) && (
                  <div className="rounded-lg border border-red-500/30 bg-red-500/10 p-3">
                    <p className="text-sm text-red-400">
                      {((createMutation.error ?? updateMutation.error) as Error)?.message}
                    </p>
                  </div>
                )}
                <div className="flex gap-3 pt-4">
                  <Button type="button" variant="secondary" onClick={closeModal} className="flex-1">Cancel</Button>
                  <Button
                    type="submit"
                    loading={createMutation.isPending || updateMutation.isPending}
                    disabled={!titleValid || !descriptionValid}
                    className="flex-1"
                  >
                    {editingId ? "Update" : "Create"}
                  </Button>
                </div>
              </form>
            </motion.div>
          </>
        )}
      </AnimatePresence>
    </motion.div>
  );
}
