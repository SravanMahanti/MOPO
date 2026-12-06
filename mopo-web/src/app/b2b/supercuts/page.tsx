"use client";

import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { motion, AnimatePresence } from "framer-motion";
import Link from "next/link";
import {
  Scissors, Plus, Play, RotateCcw, Trash2, Film,
  Clock, CheckCircle, AlertCircle, Loader2, Upload,
} from "lucide-react";
import { api, API_BASE } from "@/lib/api";
import type { ApiResponse, Supercut } from "@/lib/types";
import { Card } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Skeleton } from "@/components/ui/skeleton";
import { EmptyState } from "@/components/ui/empty-state";

const container = { hidden: { opacity: 0 }, show: { opacity: 1, transition: { staggerChildren: 0.06 } } };
const item = { hidden: { opacity: 0, y: 20 }, show: { opacity: 1, y: 0 } };

const statusConfig: Record<string, { variant: "success" | "warning" | "danger" | "secondary" | "accent"; icon: typeof CheckCircle }> = {
  READY: { variant: "success", icon: CheckCircle },
  PUBLISHED: { variant: "accent", icon: Upload },
  PROCESSING: { variant: "warning", icon: Loader2 },
  PENDING: { variant: "secondary", icon: Clock },
  FAILED: { variant: "danger", icon: AlertCircle },
};

export default function SupercutsPage() {
  const queryClient = useQueryClient();

  const { data, isLoading } = useQuery({
    queryKey: ["supercuts"],
    queryFn: () => api.get<ApiResponse<Supercut[]>>("/api/v1/supercuts"),
  });

  const deleteMutation = useMutation({
    mutationFn: (id: number) => api.delete(`/api/v1/supercuts/${id}`),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["supercuts"] }),
  });

  const reprocessMutation = useMutation({
    mutationFn: (id: number) => api.post(`/api/v1/supercuts/${id}/reprocess`),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["supercuts"] }),
  });

  const supercuts = data?.data ?? [];

  return (
    <motion.div variants={container} initial="hidden" animate="show" className="space-y-8">
      <motion.div variants={item} className="flex items-center justify-between">
        <div>
          <h1 className="text-3xl font-extrabold tracking-tight">
            <Scissors className="mr-2 inline h-8 w-8 text-[var(--mopo-primary)]" />
            Smart Clips
          </h1>
          <p className="mt-1 text-[var(--mopo-text-secondary)]">AI-powered video clips and highlights from your content.</p>
        </div>
        <Link href="/b2b/supercuts/create">
          <Button>
            <Plus className="h-4 w-4" />
            Create Smart Clip
          </Button>
        </Link>
      </motion.div>

      {isLoading ? (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {Array.from({ length: 6 }).map((_, i) => (
            <Skeleton key={i} className="h-72 rounded-[var(--radius-lg)]" />
          ))}
        </div>
      ) : supercuts.length === 0 ? (
        <motion.div variants={item}>
          <EmptyState
            icon={Scissors}
            title="No smart clips yet"
            description="Create your first AI-powered smart clip to generate highlights from your content."
            action={{ label: "Create Smart Clip", onClick: () => window.location.href = "/b2b/supercuts/create" }}
          />
        </motion.div>
      ) : (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          <AnimatePresence>
            {supercuts.map((sc) => {
              const cfg = statusConfig[sc.status] ?? statusConfig.PENDING;
              const StatusIcon = cfg.icon;
              return (
                <motion.div key={sc.id} variants={item} layout>
                  <Card className="group overflow-hidden">
                    {/* Thumbnail — the stored processedVideoUrl is a local
                        filesystem path, not a URL, so play via the backend
                        stream endpoint (Phase 2, WS3). */}
                    <div className="relative aspect-video bg-[var(--mopo-input-bg)]">
                      {sc.processedVideoUrl ? (
                        <video src={`${API_BASE}/api/v1/supercuts/${sc.id}/video`} controls preload="metadata" className="h-full w-full object-cover" />
                      ) : (
                        <div className="flex h-full items-center justify-center">
                          <Film className="h-12 w-12 text-[var(--mopo-muted)] opacity-30" />
                        </div>
                      )}
                      {sc.processedVideoUrl && (
                        <div className="absolute inset-0 flex items-center justify-center bg-black/40 opacity-0 group-hover:opacity-100 transition-opacity">
                          <Play className="h-10 w-10 text-white" />
                        </div>
                      )}
                      <div className="absolute top-2 right-2">
                        <Badge variant={cfg.variant} className="flex items-center gap-1">
                          <StatusIcon className={`h-3 w-3 ${sc.status === "PROCESSING" ? "animate-spin" : ""}`} />
                          {sc.status}
                        </Badge>
                      </div>
                      {sc.durationSeconds && (
                        <div className="absolute bottom-2 right-2 rounded bg-black/70 px-2 py-0.5 text-xs font-medium text-white">
                          {Math.floor(sc.durationSeconds / 60)}:{String(sc.durationSeconds % 60).padStart(2, "0")}
                        </div>
                      )}
                    </div>

                    {/* Info */}
                    <div className="p-4 space-y-3">
                      <Link href={`/b2b/supercuts/${sc.id}`}>
                        <h3 className="text-sm font-bold text-[var(--mopo-text-primary)] truncate hover:underline">{sc.title}</h3>
                      </Link>
                      <div className="flex flex-wrap items-center gap-2 text-xs text-[var(--mopo-muted)]">
                        {sc.promotionTitle && <Badge variant="secondary" className="text-xs">{sc.promotionTitle}</Badge>}
                        {sc.createdAt && <span className="text-[11px]">{new Date(sc.createdAt).toLocaleDateString()}</span>}
                      </div>
                      {sc.status === "FAILED" && sc.errorMessage && (
                        <p className="text-xs text-red-400 line-clamp-3" title={sc.errorMessage}>
                          Failed: {sc.errorMessage}
                        </p>
                      )}

                      {/* Actions */}
                      <div className="flex gap-2 pt-3 border-t border-[var(--mopo-border)]/50">
                        {(sc.status === "FAILED" || sc.status === "READY") && (
                          <Button
                            size="sm"
                            variant="secondary"
                            onClick={() => reprocessMutation.mutate(sc.id)}
                            loading={reprocessMutation.isPending && reprocessMutation.variables === sc.id}
                            className="flex-1"
                          >
                            <RotateCcw className="h-3 w-3" />
                            Reprocess
                          </Button>
                        )}
                        <Button
                          size="sm"
                          variant="destructive"
                          onClick={() => {
                            if (confirm("Delete this smart clip?")) deleteMutation.mutate(sc.id);
                          }}
                          loading={deleteMutation.isPending && deleteMutation.variables === sc.id}
                          className={sc.status === "FAILED" || sc.status === "READY" ? "" : "flex-1"}
                        >
                          <Trash2 className="h-3 w-3" />
                        </Button>
                      </div>
                    </div>
                  </Card>
                </motion.div>
              );
            })}
          </AnimatePresence>
        </div>
      )}
    </motion.div>
  );
}
