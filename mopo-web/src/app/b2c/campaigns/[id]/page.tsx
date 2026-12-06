"use client";

import { useEffect, useState } from "react";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { motion } from "framer-motion";
import {
  Trophy, Clock, Gift, Users, Ticket, Share2,
  Link2, Twitter, Facebook, Copy, CheckCircle2,
  Film, Star, Heart, MessageCircle, Eye,
} from "lucide-react";
import { useParams } from "next/navigation";
import { api } from "@/lib/api";
import type { ApiResponse, Campaign } from "@/lib/types";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Skeleton } from "@/components/ui/skeleton";
import { Input } from "@/components/ui/input";

interface CampaignDetail extends Campaign {
  entryActions?: EntryAction[];
  userEntryCount?: number;
  referralCode?: string;
}

interface EntryAction {
  id: string;
  type: string;
  label: string;
  entriesAwarded: number;
  completed: boolean;
}

// Backend GET /api/v1/campaigns/{id} returns data: { campaign, enabledActions,
// completedActions, userEntryCount, hasEntered, totalParticipants } — the
// campaign is NESTED, not the data itself.
interface CampaignDetailResponse {
  campaign: CampaignDetail;
  enabledActions?: { actionType: string; entriesAwarded: number }[];
  completedActions?: string[];
  userEntryCount?: number;
  hasEntered?: boolean;
  totalParticipants?: number;
}

function humanizeActionType(actionType: string): string {
  return actionType
    .split("_")
    .map((w) => w.charAt(0) + w.slice(1).toLowerCase())
    .join(" ");
}

const actionIcons: Record<string, typeof Film> = {
  WATCH_TRAILER: Film,
  RATE_MOVIE: Star,
  FAVORITE: Heart,
  COMMENT: MessageCircle,
  SHARE: Share2,
  VIEW: Eye,
  REFER: Link2,
};

function ProgressRing({ current, max, size = 120 }: { current: number; max: number; size?: number }) {
  const strokeWidth = 8;
  const radius = (size - strokeWidth) / 2;
  const circumference = radius * 2 * Math.PI;
  const progress = max > 0 ? Math.min(current / max, 1) : 0;
  const offset = circumference - progress * circumference;

  return (
    <div className="relative" style={{ width: size, height: size }}>
      <svg width={size} height={size} className="-rotate-90">
        <circle
          cx={size / 2}
          cy={size / 2}
          r={radius}
          fill="transparent"
          stroke="var(--mopo-border)"
          strokeWidth={strokeWidth}
        />
        <motion.circle
          cx={size / 2}
          cy={size / 2}
          r={radius}
          fill="transparent"
          stroke="var(--mopo-primary)"
          strokeWidth={strokeWidth}
          strokeLinecap="round"
          initial={{ strokeDashoffset: circumference }}
          animate={{ strokeDashoffset: offset }}
          transition={{ duration: 1.5, ease: "easeOut" }}
          strokeDasharray={circumference}
        />
      </svg>
      <div className="absolute inset-0 flex flex-col items-center justify-center">
        <span className="text-2xl font-extrabold">{current}</span>
        <span className="text-xs text-[var(--mopo-muted)]">entries</span>
      </div>
    </div>
  );
}

function CountdownDisplay({ endDate }: { endDate: string }) {
  const [time, setTime] = useState({ days: 0, hours: 0, minutes: 0, seconds: 0 });

  useEffect(() => {
    const calc = () => {
      const diff = Math.max(0, new Date(endDate).getTime() - Date.now());
      setTime({
        days: Math.floor(diff / 86400000),
        hours: Math.floor((diff % 86400000) / 3600000),
        minutes: Math.floor((diff % 3600000) / 60000),
        seconds: Math.floor((diff % 60000) / 1000),
      });
    };
    calc();
    const interval = setInterval(calc, 1000);
    return () => clearInterval(interval);
  }, [endDate]);

  const units = [
    { label: "Days", value: time.days },
    { label: "Hours", value: time.hours },
    { label: "Min", value: time.minutes },
    { label: "Sec", value: time.seconds },
  ];

  return (
    <div className="flex gap-3">
      {units.map((u) => (
        <div key={u.label} className="text-center">
          <div className="w-14 h-14 rounded-[var(--radius-md)] bg-[var(--mopo-input-bg)] border border-[var(--mopo-border)] flex items-center justify-center text-xl font-extrabold">
            {String(u.value).padStart(2, "0")}
          </div>
          <p className="text-[10px] text-[var(--mopo-muted)] mt-1">{u.label}</p>
        </div>
      ))}
    </div>
  );
}

export default function CampaignDetailPage() {
  const { id } = useParams<{ id: string }>();
  const queryClient = useQueryClient();
  const [copied, setCopied] = useState(false);

  const { data, isLoading } = useQuery({
    queryKey: ["campaign", id],
    queryFn: () => api.get<ApiResponse<CampaignDetailResponse>>(`/api/v1/campaigns/${id}`),
  });

  // Referral code lives on a separate auth-required endpoint; anonymous
  // visitors get an error here and the card simply stays hidden.
  const { data: referralData } = useQuery({
    queryKey: ["campaign-referral", id],
    queryFn: () => api.get<ApiResponse<{ referralCode: string; referralCount: number }>>(`/api/v1/campaigns/${id}/referral-code`),
    retry: false,
  });

  const enterMutation = useMutation({
    mutationFn: (actionType: string) =>
      api.post(`/api/v1/campaigns/${id}/enter`, { actionType }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["campaign", id] }),
  });

  // Unwrap the nested campaign and map the backend's enabledActions
  // ({actionType, entriesAwarded}) to the entry-action rows this page renders.
  const campaign = data?.data?.campaign;
  const completedActions = new Set(data?.data?.completedActions ?? []);
  const entryActions: EntryAction[] = (data?.data?.enabledActions ?? []).map((a) => ({
    id: a.actionType,
    type: a.actionType,
    label: humanizeActionType(a.actionType),
    entriesAwarded: a.entriesAwarded,
    completed: completedActions.has(a.actionType),
  }));
  const userEntryCount = data?.data?.userEntryCount ?? campaign?.userEntryCount ?? 0;
  const referralCode = referralData?.data?.referralCode;

  const copyReferral = () => {
    if (referralCode) {
      navigator.clipboard.writeText(`${window.location.origin}/b2c/campaigns/${id}?ref=${referralCode}`);
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    }
  };

  if (isLoading) {
    return (
      <div className="space-y-6">
        <Skeleton className="h-[300px] w-full rounded-[var(--radius-xl)]" />
        <Skeleton className="h-[200px] w-full" />
        <Skeleton className="h-[200px] w-full" />
      </div>
    );
  }

  if (!campaign) {
    return (
      <div className="flex flex-col items-center justify-center py-24">
        <Trophy className="h-16 w-16 text-[var(--mopo-muted)] mb-4" />
        <h2 className="text-xl font-bold">Campaign not found</h2>
      </div>
    );
  }

  const statusVariant: Record<string, "success" | "warning" | "danger" | "secondary"> = {
    ACTIVE: "success",
    UPCOMING: "warning",
    ENDED: "danger",
  };

  return (
    <motion.div initial={{ opacity: 0 }} animate={{ opacity: 1 }} className="space-y-6">
      {/* Header */}
      <div className="relative rounded-[var(--radius-xl)] overflow-hidden">
        <div className="h-[280px] bg-gradient-to-br from-[var(--mopo-primary)]/20 to-[var(--mopo-accent)]/10">
          {campaign.imageUrl ? (
            <img
              src={campaign.imageUrl}
              alt={campaign.title}
              className="h-full w-full object-cover"
            />
          ) : (
            <div className="flex h-full items-center justify-center">
              <Trophy className="h-24 w-24 text-[var(--mopo-accent)]/20" />
            </div>
          )}
          <div className="absolute inset-0 bg-gradient-to-t from-[var(--mopo-bg-start)] via-black/40 to-transparent" />
        </div>
        <div className="absolute bottom-0 left-0 right-0 p-6 md:p-8">
          <Badge variant={statusVariant[campaign.status] ?? "secondary"} className="mb-3">
            {campaign.status}
          </Badge>
          <h1 className="text-2xl md:text-4xl font-extrabold text-white">{campaign.title}</h1>
          {campaign.description && (
            <p className="mt-2 text-white/70 max-w-2xl">{campaign.description}</p>
          )}
        </div>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        {/* Main Content */}
        <div className="lg:col-span-2 space-y-6">
          {/* Countdown */}
          {campaign.endDate && campaign.status === "ACTIVE" && (
            <Card>
              <CardHeader>
                <CardTitle className="flex items-center gap-2">
                  <Clock className="h-5 w-5 text-[var(--mopo-accent)]" /> Time Remaining
                </CardTitle>
              </CardHeader>
              <CardContent>
                <CountdownDisplay endDate={campaign.endDate} />
              </CardContent>
            </Card>
          )}

          {/* Entry Actions */}
          {entryActions.length > 0 && (
            <Card>
              <CardHeader>
                <CardTitle className="flex items-center gap-2">
                  <Ticket className="h-5 w-5 text-[var(--mopo-primary)]" /> Earn Entries
                </CardTitle>
              </CardHeader>
              <CardContent className="space-y-3">
                {entryActions.map((action) => {
                  const Icon = actionIcons[action.type] ?? Ticket;
                  return (
                    <div
                      key={action.id}
                      className={`flex items-center gap-4 p-4 rounded-[var(--radius-md)] border transition-colors ${
                        action.completed
                          ? "border-emerald-500/30 bg-emerald-500/5"
                          : "border-[var(--mopo-border)] hover:border-[var(--mopo-primary)]/40"
                      }`}
                    >
                      <div
                        className="flex h-10 w-10 items-center justify-center rounded-[var(--radius-md)]"
                        style={{
                          backgroundColor: action.completed
                            ? "rgb(16 185 129 / 0.15)"
                            : "color-mix(in srgb, var(--mopo-primary) 15%, transparent)",
                        }}
                      >
                        {action.completed ? (
                          <CheckCircle2 className="h-5 w-5 text-emerald-400" />
                        ) : (
                          <Icon className="h-5 w-5 text-[var(--mopo-primary)]" />
                        )}
                      </div>
                      <div className="flex-1">
                        <p className="text-sm font-semibold">{action.label}</p>
                        <p className="text-xs text-[var(--mopo-accent)]">
                          +{action.entriesAwarded} {action.entriesAwarded === 1 ? "entry" : "entries"}
                        </p>
                      </div>
                      {!action.completed && (
                        <Button
                          size="sm"
                          onClick={() => enterMutation.mutate(action.type)}
                          loading={enterMutation.isPending}
                        >
                          Complete
                        </Button>
                      )}
                    </div>
                  );
                })}
              </CardContent>
            </Card>
          )}

          {/* Referral */}
          {referralCode && (
            <Card>
              <CardHeader>
                <CardTitle className="flex items-center gap-2">
                  <Link2 className="h-5 w-5 text-[var(--mopo-primary)]" /> Refer Friends
                </CardTitle>
              </CardHeader>
              <CardContent>
                <p className="text-sm text-[var(--mopo-text-secondary)] mb-4">
                  Share your referral link to earn bonus entries for each friend who joins!
                </p>
                <div className="flex gap-2">
                  <Input
                    readOnly
                    value={`${typeof window !== "undefined" ? window.location.origin : ""}/b2c/campaigns/${id}?ref=${referralCode}`}
                    className="text-xs"
                  />
                  <Button variant="secondary" onClick={copyReferral}>
                    {copied ? <CheckCircle2 className="h-4 w-4 text-emerald-400" /> : <Copy className="h-4 w-4" />}
                  </Button>
                </div>
              </CardContent>
            </Card>
          )}
        </div>

        {/* Sidebar */}
        <div className="space-y-6">
          {/* Progress */}
          <Card>
            <CardContent className="pt-6 flex flex-col items-center">
              <ProgressRing
                current={userEntryCount}
                max={campaign.maxEntries ?? 100}
              />
              <p className="mt-4 text-sm text-[var(--mopo-text-secondary)]">Your Entries</p>
              {campaign.maxEntries && (
                <p className="text-xs text-[var(--mopo-muted)]">Max: {campaign.maxEntries}</p>
              )}
            </CardContent>
          </Card>

          {/* Campaign Info */}
          <Card>
            <CardContent className="pt-6 space-y-4">
              {campaign.prizeDescription && (
                <div className="flex items-start gap-3">
                  <Gift className="h-5 w-5 text-[var(--mopo-accent)] flex-shrink-0 mt-0.5" />
                  <div>
                    <p className="text-xs text-[var(--mopo-muted)]">Prize</p>
                    <p className="text-sm font-semibold">{campaign.prizeDescription}</p>
                  </div>
                </div>
              )}
              {campaign.winnerCount && (
                <div className="flex items-start gap-3">
                  <Trophy className="h-5 w-5 text-[var(--mopo-accent)] flex-shrink-0 mt-0.5" />
                  <div>
                    <p className="text-xs text-[var(--mopo-muted)]">Winners</p>
                    <p className="text-sm font-semibold">{campaign.winnerCount}</p>
                  </div>
                </div>
              )}
              <div className="flex items-start gap-3">
                <Users className="h-5 w-5 text-[var(--mopo-primary)] flex-shrink-0 mt-0.5" />
                <div>
                  <p className="text-xs text-[var(--mopo-muted)]">Participants</p>
                  <p className="text-sm font-semibold">{campaign.uniqueParticipants ?? 0}</p>
                </div>
              </div>
              <div className="flex items-start gap-3">
                <Ticket className="h-5 w-5 text-[var(--mopo-primary)] flex-shrink-0 mt-0.5" />
                <div>
                  <p className="text-xs text-[var(--mopo-muted)]">Total Entries</p>
                  <p className="text-sm font-semibold">{campaign.totalEntries ?? 0}</p>
                </div>
              </div>
            </CardContent>
          </Card>

          {/* Share */}
          <Card>
            <CardHeader>
              <CardTitle className="text-sm flex items-center gap-2">
                <Share2 className="h-4 w-4" /> Share Campaign
              </CardTitle>
            </CardHeader>
            <CardContent className="flex gap-2">
              <Button variant="secondary" size="icon" className="flex-1" onClick={() => window.open(`https://twitter.com/intent/tweet?url=${encodeURIComponent(window.location.href)}&text=${encodeURIComponent(campaign.title)}`, "_blank")}>
                <Twitter className="h-4 w-4" />
              </Button>
              <Button variant="secondary" size="icon" className="flex-1" onClick={() => window.open(`https://www.facebook.com/sharer/sharer.php?u=${encodeURIComponent(window.location.href)}`, "_blank")}>
                <Facebook className="h-4 w-4" />
              </Button>
              <Button variant="secondary" size="icon" className="flex-1" onClick={() => { navigator.clipboard.writeText(window.location.href); }}>
                <Copy className="h-4 w-4" />
              </Button>
            </CardContent>
          </Card>
        </div>
      </div>
    </motion.div>
  );
}
