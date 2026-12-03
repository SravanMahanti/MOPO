"use client";

import { use } from "react";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { motion } from "framer-motion";
import Link from "next/link";
import { useRouter } from "next/navigation";
import {
  Scissors, ArrowLeft, RotateCcw, Trash2, Upload,
  CheckCircle, AlertCircle, Loader2, Film, Calendar,
} from "lucide-react";
import { api, API_BASE } from "@/lib/api";
import type { ApiResponse, Supercut } from "@/lib/types";
import { Card, CardHeader, CardTitle, CardContent } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Skeleton } from "@/components/ui/skeleton";

/**
 * Supercut detail — new in Phase 2, WS3. The Thymeleaf view-supercut
 * page is deleted; this replaces it. The video plays through the
 * backend stream endpoint (GET /api/v1/supercuts/{id}/video) because
 * the stored processedVideoUrl is a local filesystem path, not a URL.
 */
export default function SupercutDetailPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const router = useRouter();
  const queryClient = useQueryClient();

  const { data, isLoading, isError } = useQuery({
    queryKey: ["supercut", id],
    queryFn: () => api.get<ApiResponse<Supercut>>(`/api/v1/supercuts/${id}`),
  });
  const supercut = data?.data;

  const publishMutation = useMutation({
    mutationFn: () => api.post<ApiResponse<Supercut>>(`/api/v1/supercuts/${id}/publish`),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["supercut", id] }),
  });
  const reprocessMutation = useMutation({
    mutationFn: () => api.post<ApiResponse<Supercut>>(`/api/v1/supercuts/${id}/reprocess`),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["supercut", id] }),
  });
  const deleteMutation = useMutation({
    mutationFn: () => api.delete(`/api/v1/supercuts/${id}`),
    onSuccess: () => router.push("/b2b/supercuts"),
  });

  if (isLoading) {
    return (
      <div className="space-y-6">
        <Skeleton className="h-10 w-64" />
        <Skeleton className="aspect-video w-full rounded-[var(--radius-lg)]" />
        <Skeleton className="h-40 w-full" />
      </div>
    );
  }

  if (isError || !supercut) {
    return (
      <div className="space-y-6">
        <Link href="/b2b/supercuts" className="inline-flex items-center gap-1 text-sm text-[var(--mopo-text-secondary)] hover:text-[var(--mopo-text-primary)]">
          <ArrowLeft className="h-4 w-4" /> Back to Supercuts
        </Link>
        <Card>
          <CardContent className="py-12 text-center">
            <AlertCircle className="mx-auto mb-3 h-10 w-10 text-red-400" />
            <p className="text-[var(--mopo-text-primary)]">Supercut not found.</p>
            <p className="mt-1 text-sm text-[var(--mopo-text-secondary)]">It may have been deleted.</p>
          </CardContent>
        </Card>
      </div>
    );
  }

  return (
    <motion.div initial={{ opacity: 0 }} animate={{ opacity: 1 }} className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <Link href="/b2b/supercuts" className="inline-flex items-center gap-1 text-sm text-[var(--mopo-text-secondary)] hover:text-[var(--mopo-text-primary)]">
            <ArrowLeft className="h-4 w-4" /> Back to Supercuts
          </Link>
          <h1 className="mt-2 text-3xl font-extrabold tracking-tight">
            <Scissors className="mr-2 inline h-8 w-8 text-[var(--mopo-accent)]" />
            {supercut.title}
          </h1>
        </div>
        <Badge variant={supercut.status === "READY" ? "success" : supercut.status === "PUBLISHED" ? "accent" : supercut.status === "FAILED" ? "danger" : "secondary"}>
          {supercut.status}
        </Badge>
      </div>

      {/* Video player */}
      <Card className="overflow-hidden">
        <CardContent className="p-0">
          {supercut.processedVideoUrl ? (
            <video
              src={`${API_BASE}/api/v1/supercuts/${supercut.id}/video`}
              controls
              preload="metadata"
              className="aspect-video w-full bg-black object-contain"
            />
          ) : (
            <div className="flex aspect-video items-center justify-center bg-[var(--mopo-input-bg)]">
              <Film className="h-16 w-16 text-[var(--mopo-muted)] opacity-30" />
            </div>
          )}
        </CardContent>
      </Card>

      {supercut.errorMessage && (
        <div className="rounded-lg border border-red-500/20 bg-red-500/10 px-3 py-2 text-sm text-red-400">
          {supercut.errorMessage}
        </div>
      )}

      <div className="grid gap-6 lg:grid-cols-2">
        {/* Details */}
        <Card>
          <CardHeader>
            <CardTitle>Details</CardTitle>
          </CardHeader>
          <CardContent className="space-y-3 text-sm">
            <div className="flex justify-between">
              <span className="text-[var(--mopo-text-secondary)]">Clip window</span>
              <span className="font-medium text-[var(--mopo-text-primary)]">
                {supercut.startTimeSeconds}s – {supercut.endTimeSeconds}s
                {supercut.durationSeconds ? ` (${supercut.durationSeconds}s)` : ""}
              </span>
            </div>
            {supercut.promotionTitle && (
              <div className="flex justify-between">
                <span className="text-[var(--mopo-text-secondary)]">Promotion</span>
                <span className="font-medium text-[var(--mopo-text-primary)]">{supercut.promotionTitle}</span>
              </div>
            )}
            {supercut.createdAt && (
              <div className="flex justify-between">
                <span className="text-[var(--mopo-text-secondary)]">Created</span>
                <span className="font-medium text-[var(--mopo-text-primary)]">
                  <Calendar className="mr-1 inline h-3 w-3" />
                  {new Date(supercut.createdAt).toLocaleString()}
                </span>
              </div>
            )}
            {supercut.publishedAt && (
              <div className="flex justify-between">
                <span className="text-[var(--mopo-text-secondary)]">Published</span>
                <span className="font-medium text-[var(--mopo-text-primary)]">{new Date(supercut.publishedAt).toLocaleString()}</span>
              </div>
            )}
            {supercut.sourceVideoUrl && (
              <div className="flex justify-between gap-4">
                <span className="shrink-0 text-[var(--mopo-text-secondary)]">Source</span>
                <span className="truncate font-medium text-[var(--mopo-text-primary)]" title={supercut.sourceVideoUrl}>{supercut.sourceVideoUrl}</span>
              </div>
            )}
          </CardContent>
        </Card>

        {/* Actions */}
        <Card>
          <CardHeader>
            <CardTitle>Actions</CardTitle>
          </CardHeader>
          <CardContent className="space-y-3">
            {supercut.status === "READY" && (
              <Button
                onClick={() => publishMutation.mutate()}
                loading={publishMutation.isPending}
                className="w-full"
              >
                <Upload className="h-4 w-4" /> Publish to Instagram
              </Button>
            )}
            {(supercut.status === "FAILED" || supercut.status === "READY") && (
              <Button
                variant="secondary"
                onClick={() => reprocessMutation.mutate()}
                loading={reprocessMutation.isPending}
                className="w-full"
              >
                <RotateCcw className="h-4 w-4" /> Reprocess
              </Button>
            )}
            <Button
              variant="destructive"
              onClick={() => {
                if (confirm("Delete this smart clip?")) deleteMutation.mutate();
              }}
              loading={deleteMutation.isPending}
              className="w-full"
            >
              <Trash2 className="h-4 w-4" /> Delete
            </Button>
            {publishMutation.isError && (
              <p className="text-sm text-red-400">{(publishMutation.error as Error).message}</p>
            )}
            {reprocessMutation.isError && (
              <p className="text-sm text-red-400">{(reprocessMutation.error as Error).message}</p>
            )}
            {supercut.status === "PROCESSING" && (
              <p className="flex items-center gap-2 text-sm text-[var(--mopo-text-secondary)]">
                <Loader2 className="h-4 w-4 animate-spin" /> Still processing — check back shortly.
              </p>
            )}
            {supercut.status === "PUBLISHED" && (
              <p className="flex items-center gap-2 text-sm text-emerald-400">
                <CheckCircle className="h-4 w-4" /> Published to Instagram.
              </p>
            )}
          </CardContent>
        </Card>
      </div>
    </motion.div>
  );
}
