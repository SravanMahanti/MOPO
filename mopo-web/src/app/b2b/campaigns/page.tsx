"use client";

import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { motion } from "framer-motion";
import Link from "next/link";
import { useRouter } from "next/navigation";
import {
  Trophy, Plus, Users, Calendar, BarChart3,
  Play, Square, Award, ArrowRight,
} from "lucide-react";
import { api } from "@/lib/api";
import type { ApiResponse, Campaign } from "@/lib/types";
import { Card, CardHeader, CardTitle, CardContent } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Skeleton } from "@/components/ui/skeleton";
import { EmptyState } from "@/components/ui/empty-state";

const container = { hidden: { opacity: 0 }, show: { opacity: 1, transition: { staggerChildren: 0.06 } } };
const item = { hidden: { opacity: 0, y: 20 }, show: { opacity: 1, y: 0 } };

/** GET /api/v1/b2b/campaigns returns `data: { campaigns, stats }`, not a flat array. */
function campaignsFromListPayload(data: unknown): Campaign[] {
  if (!data || typeof data !== "object") return [];
  const d = data as { campaigns?: Campaign[]; liveCampaigns?: Campaign[]; allCampaigns?: Campaign[] };
  if (Array.isArray(data)) return data as Campaign[];
  const live = Array.isArray(d.liveCampaigns) ? d.liveCampaigns : [];
  const all = Array.isArray(d.allCampaigns) ? d.allCampaigns : [];
  const own = Array.isArray(d.campaigns) ? d.campaigns : [];
  const byId = new Map<number, Campaign>();
  for (const c of [...live, ...all, ...own]) {
    if (c && typeof c.id === "number") byId.set(c.id, c);
  }
  return Array.from(byId.values());
}

const statusVariant: Record<string, "success" | "warning" | "danger" | "secondary" | "accent"> = {
  ACTIVE: "success",
  DRAFT: "secondary",
  ENDED: "warning",
  CANCELLED: "danger",
};

export default function CampaignsPage() {
  const queryClient = useQueryClient();
  const router = useRouter();

  const { data, isLoading } = useQuery({
    queryKey: ["b2b-campaigns"],
    queryFn: () => api.get<ApiResponse<Campaign[]>>("/api/v1/b2b/campaigns"),
  });

  const activateMutation = useMutation({
    mutationFn: (id: number) => api.post(`/api/v1/b2b/campaigns/${id}/activate`),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["b2b-campaigns"] }),
  });

  const endMutation = useMutation({
    mutationFn: (id: number) => api.post(`/api/v1/b2b/campaigns/${id}/end`),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["b2b-campaigns"] }),
  });

  const selectWinnersMutation = useMutation({
    mutationFn: (id: number) => api.post(`/api/v1/b2b/campaigns/${id}/select-winners`),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["b2b-campaigns"] }),
  });

  const campaigns = data?.success ? campaignsFromListPayload(data.data) : [];

  return (
    <motion.div variants={container} initial="hidden" animate="show" className="space-y-8">
      <motion.div variants={item} className="flex items-center justify-between">
        <div>
          <h1 className="text-3xl font-extrabold tracking-tight">
            <Trophy className="mr-2 inline h-8 w-8 text-[var(--mopo-accent)]" />
            Campaigns
          </h1>
          <p className="mt-1 text-[var(--mopo-text-secondary)]">Manage Movie Lover engagement campaigns and contests.</p>
        </div>
        <Button onClick={() => router.push("/b2b/campaigns/create")}>
          <Plus className="h-4 w-4" />
          New Campaign
        </Button>
      </motion.div>

      {isLoading ? (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {Array.from({ length: 6 }).map((_, i) => (
            <Skeleton key={i} className="h-64 rounded-[var(--radius-lg)]" />
          ))}
        </div>
      ) : campaigns.length === 0 ? (
        <motion.div variants={item}>
          <EmptyState
            icon={Trophy}
            title="No campaigns yet"
            description="Create your first campaign to engage Movie Lovers with contests, sweepstakes, and more."
            action={{ label: "Create Campaign", onClick: () => router.push("/b2b/campaigns/create") }}
          />
        </motion.div>
      ) : (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {campaigns.map((campaign) => (
            <motion.div key={campaign.id} variants={item}>
              <Card className="group flex flex-col overflow-hidden">
                {campaign.imageUrl && (
                  <div className="aspect-video overflow-hidden bg-[var(--mopo-input-bg)]">
                    <img
                      src={campaign.imageUrl}
                      alt={campaign.title}
                      className="h-full w-full object-cover transition-transform duration-300 group-hover:scale-105"
                    />
                  </div>
                )}
                <div className="flex flex-1 flex-col p-5 space-y-3">
                  <div className="flex items-start justify-between">
                    <h3 className="text-base font-bold text-[var(--mopo-text-primary)] line-clamp-1">{campaign.title}</h3>
                    <Badge variant={statusVariant[campaign.status] ?? "secondary"}>{campaign.status}</Badge>
                  </div>
                  {campaign.description && (
                    <p className="text-sm text-[var(--mopo-text-secondary)] line-clamp-2">{campaign.description}</p>
                  )}
                  <div className="grid grid-cols-2 gap-3 text-xs">
                    <div className="flex items-center gap-2 p-2 rounded-lg bg-white/5">
                      <Users className="h-4 w-4 text-[var(--mopo-muted)]" />
                      <div>
                        <div className="font-semibold text-[var(--mopo-text-primary)]">{campaign.uniqueParticipants ?? 0}</div>
                        <div className="text-[var(--mopo-muted)]">participants</div>
                      </div>
                    </div>
                    <div className="flex items-center gap-2 p-2 rounded-lg bg-white/5">
                      <BarChart3 className="h-4 w-4 text-[var(--mopo-muted)]" />
                      <div>
                        <div className="font-semibold text-[var(--mopo-text-primary)]">{campaign.totalEntries ?? 0}</div>
                        <div className="text-[var(--mopo-muted)]">entries</div>
                      </div>
                    </div>
                  </div>
                  {campaign.endDate && (
                    <div className="flex items-center gap-2 text-xs text-[var(--mopo-muted)]">
                      <Calendar className="h-3.5 w-3.5" />
                      Ends {new Date(campaign.endDate).toLocaleDateString()}
                    </div>
                  )}
                  {campaign.movieTitle && (
                    <Badge variant="secondary" className="self-start">{campaign.movieTitle}</Badge>
                  )}

                  <div className="flex flex-col gap-2 mt-auto pt-4 border-t border-[var(--mopo-border)]/50">
                    <Link href={`/b2b/campaigns/${campaign.id}`} className="w-full">
                      <Button variant="secondary" size="sm" className="w-full justify-center">
                        View Details <ArrowRight className="ml-1 h-3 w-3" />
                      </Button>
                    </Link>
                    <div className="flex gap-2">
                      {campaign.status === "DRAFT" && (
                        <Button
                          size="sm"
                          onClick={() => activateMutation.mutate(campaign.id)}
                          loading={activateMutation.isPending && activateMutation.variables === campaign.id}
                          className="flex-1"
                        >
                          <Play className="h-3 w-3" /> Activate
                        </Button>
                      )}
                      {campaign.status === "ACTIVE" && (
                        <Button
                          size="sm"
                          variant="outline"
                          onClick={() => endMutation.mutate(campaign.id)}
                          loading={endMutation.isPending && endMutation.variables === campaign.id}
                          className="flex-1"
                        >
                          <Square className="h-3 w-3" /> End
                        </Button>
                      )}
                      {campaign.status === "ENDED" && (
                        <Button
                          size="sm"
                          onClick={() => selectWinnersMutation.mutate(campaign.id)}
                          loading={selectWinnersMutation.isPending && selectWinnersMutation.variables === campaign.id}
                          className="flex-1"
                        >
                          <Award className="h-3 w-3" /> Winners
                        </Button>
                      )}
                    </div>
                  </div>
                </div>
              </Card>
            </motion.div>
          ))}
        </div>
      )}
    </motion.div>
  );
}
