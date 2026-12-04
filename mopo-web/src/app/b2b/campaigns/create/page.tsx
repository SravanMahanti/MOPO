"use client";

import { useState } from "react";
import { useQuery, useMutation } from "@tanstack/react-query";
import { motion } from "framer-motion";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { Trophy, ArrowLeft, Plus } from "lucide-react";
import { api } from "@/lib/api";
import type { ApiResponse, Campaign, Movie } from "@/lib/types";
import { Card, CardHeader, CardTitle, CardContent, CardDescription } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";

const campaignTypes = [
  "MEET_AND_GREET",
  "PREMIERE_TICKETS",
  "SIGNED_MERCHANDISE",
  "VIDEO_CALL_WITH_STAR",
  "EXCLUSIVE_SCREENING",
  "FAN_EVENT",
  "EARLY_TRAILER_ACCESS",
  "CUSTOM_PRIZE",
];

const winnerMethods = ["RANDOM_DRAW", "MOST_ENTRIES", "STUDIO_PICKS"];

const entryActions = [
  "ONE_CLICK_ENTER",
  "SHARE_WHATSAPP",
  "SHARE_INSTAGRAM",
  "SHARE_TWITTER",
  "REFER_FRIEND",
  "WRITE_REVIEW",
  "WATCH_TRAILER",
  "COMPLETE_QUIZ",
  "DAILY_CHECK_IN",
  "SUBMIT_FAN_ART",
];

/**
 * Campaign create form — new in Phase 2, WS3. The Thymeleaf
 * campaigns/create page is deleted, and the list page's "New Campaign"
 * button used to do nothing. Posts JSON to POST /api/v1/b2b/campaigns.
 * Dates come from datetime-local inputs ("2026-12-01T10:00"); the
 * backend parses them with LocalDateTime.parse, which needs seconds,
 * so ":00" is appended here.
 */
export default function CampaignCreatePage() {
  const router = useRouter();
  const [title, setTitle] = useState("");
  const [description, setDescription] = useState("");
  const [campaignType, setCampaignType] = useState(campaignTypes[0]);
  const [prizeDescription, setPrizeDescription] = useState("");
  const [imageUrl, setImageUrl] = useState("");
  const [movieId, setMovieId] = useState("");
  const [winnerSelectionMethod, setWinnerSelectionMethod] = useState(winnerMethods[0]);
  const [winnerCount, setWinnerCount] = useState("1");
  const [maxEntries, setMaxEntries] = useState("");
  const [geoRestriction, setGeoRestriction] = useState("");
  const [startDate, setStartDate] = useState("");
  const [endDate, setEndDate] = useState("");
  const [selectedActions, setSelectedActions] = useState<string[]>(["ONE_CLICK_ENTER"]);

  const { data: moviesData } = useQuery({
    queryKey: ["movies-search"],
    queryFn: async () => {
      const response = await api.get<{ data: Movie[] }>("/api/v1/analytics/movies/search", {
        params: { limit: 50 },
      });
      return response.data ?? [];
    },
  });

  const createMutation = useMutation({
    mutationFn: () => {
      const withSeconds = (v: string) => (v && v.length === 16 ? `${v}:00` : v || undefined);
      return api.post<ApiResponse<Campaign>>("/api/v1/b2b/campaigns", {
        title,
        description: description || undefined,
        campaignType,
        prizeDescription: prizeDescription || undefined,
        imageUrl: imageUrl || undefined,
        movieId: movieId ? Number(movieId) : undefined,
        winnerSelectionMethod,
        winnerCount: Number(winnerCount) || 1,
        maxEntries: maxEntries ? Number(maxEntries) : undefined,
        geoRestriction: geoRestriction || undefined,
        startDate: withSeconds(startDate),
        endDate: withSeconds(endDate),
        entryActions: selectedActions,
      });
    },
    onSuccess: (res) => {
      const created = res.data;
      router.push(created?.id ? `/b2b/campaigns/${created.id}` : "/b2b/campaigns");
    },
  });

  const toggleAction = (action: string) => {
    setSelectedActions((prev) =>
      prev.includes(action) ? prev.filter((a) => a !== action) : [...prev, action]
    );
  };

  const canSubmit = title.trim().length > 0 && selectedActions.length > 0;

  return (
    <motion.div initial={{ opacity: 0 }} animate={{ opacity: 1 }} className="mx-auto max-w-3xl space-y-6">
      <div>
        <Link href="/b2b/campaigns" className="inline-flex items-center gap-1 text-sm text-[var(--mopo-text-secondary)] hover:text-[var(--mopo-text-primary)]">
          <ArrowLeft className="h-4 w-4" /> Back to Campaigns
        </Link>
        <h1 className="mt-2 text-3xl font-extrabold tracking-tight">
          <Trophy className="mr-2 inline h-8 w-8 text-[var(--mopo-accent)]" />
          New Campaign
        </h1>
        <p className="mt-1 text-[var(--mopo-text-secondary)]">Create a Movie Lover engagement campaign or contest.</p>
      </div>

      <Card>
        <CardHeader>
          <CardTitle>Campaign Details</CardTitle>
          <CardDescription>Title and type are required. Entry actions decide how Movie Lovers enter.</CardDescription>
        </CardHeader>
        <CardContent>
          <form
            onSubmit={(e) => {
              e.preventDefault();
              if (canSubmit) createMutation.mutate();
            }}
            className="space-y-4"
          >
            <div className="space-y-2">
              <label className="text-sm font-medium text-[var(--mopo-text-primary)]">Title *</label>
              <Input value={title} onChange={(e) => setTitle(e.target.value)} placeholder="Pushpa 3 Premiere Giveaway" />
            </div>
            <div className="space-y-2">
              <label className="text-sm font-medium text-[var(--mopo-text-primary)]">Description</label>
              <textarea
                value={description}
                onChange={(e) => setDescription(e.target.value)}
                placeholder="What is this campaign about?"
                rows={3}
                className="flex w-full rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] px-4 py-2 text-sm text-[var(--mopo-text-primary)] placeholder:text-[var(--mopo-muted)] focus:border-[var(--mopo-primary)] focus:outline-none"
              />
            </div>
            <div className="grid gap-4 sm:grid-cols-2">
              <div className="space-y-2">
                <label className="text-sm font-medium text-[var(--mopo-text-primary)]">Campaign Type *</label>
                <select
                  value={campaignType}
                  onChange={(e) => setCampaignType(e.target.value)}
                  className="flex h-10 w-full rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] px-4 text-sm text-[var(--mopo-text-primary)] focus:border-[var(--mopo-primary)] focus:outline-none"
                >
                  {campaignTypes.map((t) => <option key={t} value={t}>{t.replaceAll("_", " ")}</option>)}
                </select>
              </div>
              <div className="space-y-2">
                <label className="text-sm font-medium text-[var(--mopo-text-primary)]">Movie (optional)</label>
                <select
                  value={movieId}
                  onChange={(e) => setMovieId(e.target.value)}
                  className="flex h-10 w-full rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] px-4 text-sm text-[var(--mopo-text-primary)] focus:border-[var(--mopo-primary)] focus:outline-none"
                >
                  <option value="">No linked movie</option>
                  {(moviesData ?? []).map((m) => (
                    <option key={m.id} value={m.id}>{m.title}</option>
                  ))}
                </select>
              </div>
            </div>
            <div className="space-y-2">
              <label className="text-sm font-medium text-[var(--mopo-text-primary)]">Prize Description</label>
              <Input value={prizeDescription} onChange={(e) => setPrizeDescription(e.target.value)} placeholder="Win 2 premiere tickets for Pushpa 3" />
            </div>
            <div className="space-y-2">
              <label className="text-sm font-medium text-[var(--mopo-text-primary)]">Image URL</label>
              <Input value={imageUrl} onChange={(e) => setImageUrl(e.target.value)} placeholder="https://…" />
            </div>
            <div className="grid gap-4 sm:grid-cols-3">
              <div className="space-y-2">
                <label className="text-sm font-medium text-[var(--mopo-text-primary)]">Winner Selection</label>
                <select
                  value={winnerSelectionMethod}
                  onChange={(e) => setWinnerSelectionMethod(e.target.value)}
                  className="flex h-10 w-full rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] px-4 text-sm text-[var(--mopo-text-primary)] focus:border-[var(--mopo-primary)] focus:outline-none"
                >
                  {winnerMethods.map((m) => <option key={m} value={m}>{m.replaceAll("_", " ")}</option>)}
                </select>
              </div>
              <div className="space-y-2">
                <label className="text-sm font-medium text-[var(--mopo-text-primary)]">Winners</label>
                <Input type="number" value={winnerCount} onChange={(e) => setWinnerCount(e.target.value)} min={1} />
              </div>
              <div className="space-y-2">
                <label className="text-sm font-medium text-[var(--mopo-text-primary)]">Max Entries (optional)</label>
                <Input type="number" value={maxEntries} onChange={(e) => setMaxEntries(e.target.value)} min={1} />
              </div>
            </div>
            <div className="space-y-2">
              <label className="text-sm font-medium text-[var(--mopo-text-primary)]">Geo Restriction (optional)</label>
              <Input value={geoRestriction} onChange={(e) => setGeoRestriction(e.target.value)} placeholder="India" />
            </div>
            <div className="grid gap-4 sm:grid-cols-2">
              <div className="space-y-2">
                <label className="text-sm font-medium text-[var(--mopo-text-primary)]">Start Date</label>
                <Input type="datetime-local" value={startDate} onChange={(e) => setStartDate(e.target.value)} />
              </div>
              <div className="space-y-2">
                <label className="text-sm font-medium text-[var(--mopo-text-primary)]">End Date</label>
                <Input type="datetime-local" value={endDate} onChange={(e) => setEndDate(e.target.value)} />
              </div>
            </div>
            <div className="space-y-2">
              <label className="text-sm font-medium text-[var(--mopo-text-primary)]">Entry Actions *</label>
              <div className="flex flex-wrap gap-2">
                {entryActions.map((action) => (
                  <label key={action} className="flex cursor-pointer items-center gap-2 rounded-full border border-[var(--mopo-border)] px-3 py-1.5 text-xs">
                    <input
                      type="checkbox"
                      checked={selectedActions.includes(action)}
                      onChange={() => toggleAction(action)}
                      className="rounded border-[var(--mopo-border)]"
                    />
                    <span className="text-[var(--mopo-text-primary)]">{action.replaceAll("_", " ")}</span>
                  </label>
                ))}
              </div>
            </div>
            {createMutation.isError && (
              <div className="rounded-lg border border-red-500/20 bg-red-500/10 px-3 py-2 text-xs text-red-400">
                {(createMutation.error as Error)?.message || "Failed to create campaign."}
              </div>
            )}
            <Button type="submit" disabled={!canSubmit} loading={createMutation.isPending} className="w-full">
              <Plus className="h-4 w-4" /> Create Campaign
            </Button>
          </form>
        </CardContent>
      </Card>
    </motion.div>
  );
}
