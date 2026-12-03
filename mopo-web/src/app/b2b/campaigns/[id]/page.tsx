"use client";

import { use } from "react";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { motion } from "framer-motion";
import Link from "next/link";
import {
  Trophy, Users, BarChart3, Calendar, ArrowLeft,
  Award, Play, Square, Clock, Ticket,
} from "lucide-react";
import { PieChart, Pie, Cell, ResponsiveContainer, Tooltip, BarChart, Bar, XAxis, YAxis, CartesianGrid } from "recharts";
import { api } from "@/lib/api";
import type { ApiResponse, Campaign } from "@/lib/types";
import { StatCard } from "@/components/ui/stat-card";
import { Card, CardHeader, CardTitle, CardContent, CardDescription } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Skeleton } from "@/components/ui/skeleton";
import { DataTable } from "@/components/ui/data-table";
import { Avatar } from "@/components/ui/avatar";

const container = { hidden: { opacity: 0 }, show: { opacity: 1, transition: { staggerChildren: 0.06 } } };
const item = { hidden: { opacity: 0, y: 20 }, show: { opacity: 1, y: 0 } };

const ENTRY_COLORS = ["var(--mopo-primary)", "var(--mopo-accent)", "#10b981", "#8b5cf6", "#3b82f6"];

const chartTooltipStyle = {
  contentStyle: {
    backgroundColor: "var(--mopo-modal-bg)",
    border: "1px solid var(--mopo-border)",
    borderRadius: "var(--radius-md)",
    color: "var(--mopo-text-primary)",
    fontSize: 13,
  },
};

const statusVariant: Record<string, "success" | "warning" | "danger" | "secondary"> = {
  ACTIVE: "success",
  DRAFT: "secondary",
  ENDED: "warning",
  CANCELLED: "danger",
};

export default function CampaignDetailPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const queryClient = useQueryClient();

  const { data, isLoading } = useQuery({
    queryKey: ["campaign-detail", id],
    queryFn: () => api.get<ApiResponse<any>>(`/api/v1/b2b/campaigns/${id}`),
  });

  const { data: analyticsData } = useQuery({
    queryKey: ["campaign-analytics", id],
    queryFn: () => api.get<ApiResponse<any>>(`/api/v1/b2b/campaigns/${id}/analytics`),
  });

  const activateMutation = useMutation({
    mutationFn: () => api.post(`/api/v1/b2b/campaigns/${id}/activate`),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["campaign-detail", id] }),
  });

  const endMutation = useMutation({
    mutationFn: () => api.post(`/api/v1/b2b/campaigns/${id}/end`),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["campaign-detail", id] }),
  });

  const selectWinnersMutation = useMutation({
    mutationFn: () => api.post(`/api/v1/b2b/campaigns/${id}/select-winners`),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["campaign-detail", id] }),
  });

  const campaign: Campaign & Record<string, any> = data?.data ?? {};
  const analytics = analyticsData?.data;
  const entryBreakdown = analytics?.entryBreakdown ?? [];
  const participants = analytics?.participants ?? campaign.participants ?? [];
  const winners = analytics?.winners ?? campaign.winners ?? [];
  const dailyEntries = analytics?.dailyEntries ?? [];

  const participantColumns = [
    {
      key: "name",
      header: "Participant",
      render: (p: any) => (
        <div className="flex items-center gap-2">
          <Avatar name={p.name ?? p.userName ?? "User"} size="sm" />
          <span>{p.name ?? p.userName}</span>
        </div>
      ),
    },
    { key: "entries", header: "Entries" },
    { key: "joinedAt", header: "Joined", render: (p: any) => p.joinedAt ? new Date(p.joinedAt).toLocaleDateString() : "—" },
    {
      key: "isWinner",
      header: "Status",
      render: (p: any) => p.isWinner ? <Badge variant="accent">Winner</Badge> : <Badge variant="secondary">Participant</Badge>,
    },
  ];

  return (
    <motion.div variants={container} initial="hidden" animate="show" className="space-y-8">
      {/* Header */}
      <motion.div variants={item}>
        <Link href="/b2b/campaigns" className="inline-flex items-center gap-2 text-sm text-[var(--mopo-muted)] hover:text-[var(--mopo-text-primary)] mb-4 transition-colors">
          <ArrowLeft className="h-4 w-4" /> Back to Campaigns
        </Link>
        {isLoading ? (
          <Skeleton className="h-12 w-64" />
        ) : (
          <div className="flex items-start justify-between">
            <div>
              <h1 className="text-3xl font-extrabold tracking-tight">{campaign.title}</h1>
              <p className="mt-1 text-[var(--mopo-text-secondary)]">{campaign.description}</p>
              <div className="mt-3 flex items-center gap-3">
                <Badge variant={statusVariant[campaign.status] ?? "secondary"} className="text-sm">
                  {campaign.status}
                </Badge>
                {campaign.campaignType && <Badge variant="secondary">{campaign.campaignType}</Badge>}
                {campaign.movieTitle && <Badge variant="accent">{campaign.movieTitle}</Badge>}
              </div>
            </div>
            <div className="flex gap-2">
              {campaign.status === "DRAFT" && (
                <Button onClick={() => activateMutation.mutate()} loading={activateMutation.isPending}>
                  <Play className="h-4 w-4" /> Activate
                </Button>
              )}
              {campaign.status === "ACTIVE" && (
                <Button variant="outline" onClick={() => endMutation.mutate()} loading={endMutation.isPending}>
                  <Square className="h-4 w-4" /> End Campaign
                </Button>
              )}
              {campaign.status === "ENDED" && (
                <Button onClick={() => selectWinnersMutation.mutate()} loading={selectWinnersMutation.isPending}>
                  <Award className="h-4 w-4" /> Select Winners
                </Button>
              )}
            </div>
          </div>
        )}
      </motion.div>

      {/* Stats */}
      {isLoading ? (
        <div className="grid gap-4 sm:grid-cols-4">
          {Array.from({ length: 4 }).map((_, i) => <Skeleton key={i} className="h-36 rounded-[var(--radius-lg)]" />)}
        </div>
      ) : (
        <motion.div variants={item} className="grid gap-4 sm:grid-cols-4">
          <StatCard icon={Users} label="Participants" value={campaign.uniqueParticipants ?? 0} iconColor="#3b82f6" />
          <StatCard icon={Ticket} label="Total Entries" value={campaign.totalEntries ?? 0} iconColor="var(--mopo-primary)" />
          <StatCard icon={Award} label="Winners" value={campaign.winnerCount ?? 0} iconColor="var(--mopo-accent)" />
          <StatCard icon={Calendar} label="Days Left" value={
            campaign.endDate
              ? Math.max(0, Math.ceil((new Date(campaign.endDate).getTime() - Date.now()) / 86400000))
              : "∞"
          } iconColor="#10b981" />
        </motion.div>
      )}

      {/* Charts Row */}
      <div className="grid gap-6 lg:grid-cols-2">
        {/* Entry Breakdown */}
        <motion.div variants={item}>
          <Card>
            <CardHeader>
              <CardTitle>Entry Breakdown</CardTitle>
            </CardHeader>
            <CardContent>
              {entryBreakdown.length > 0 ? (
                <ResponsiveContainer width="100%" height={240}>
                  <PieChart>
                    <Pie data={entryBreakdown} cx="50%" cy="50%" innerRadius={50} outerRadius={80} paddingAngle={3} dataKey="count">
                      {entryBreakdown.map((_: any, i: number) => (
                        <Cell key={i} fill={ENTRY_COLORS[i % ENTRY_COLORS.length]} />
                      ))}
                    </Pie>
                    <Tooltip {...chartTooltipStyle} />
                  </PieChart>
                </ResponsiveContainer>
              ) : (
                <p className="py-12 text-center text-sm text-[var(--mopo-muted)]">No entry data available yet.</p>
              )}
            </CardContent>
          </Card>
        </motion.div>

        {/* Daily Entries */}
        <motion.div variants={item}>
          <Card>
            <CardHeader>
              <CardTitle>Daily Entries</CardTitle>
            </CardHeader>
            <CardContent>
              {dailyEntries.length > 0 ? (
                <ResponsiveContainer width="100%" height={240}>
                  <BarChart data={dailyEntries}>
                    <CartesianGrid strokeDasharray="3 3" stroke="var(--mopo-border)" />
                    <XAxis dataKey="date" stroke="var(--mopo-muted)" fontSize={12} />
                    <YAxis stroke="var(--mopo-muted)" fontSize={12} />
                    <Tooltip {...chartTooltipStyle} />
                    <Bar dataKey="entries" fill="var(--mopo-primary)" radius={[4, 4, 0, 0]} />
                  </BarChart>
                </ResponsiveContainer>
              ) : (
                <p className="py-12 text-center text-sm text-[var(--mopo-muted)]">No daily entry data yet.</p>
              )}
            </CardContent>
          </Card>
        </motion.div>
      </div>

      {/* Winners Section */}
      {winners.length > 0 && (
        <motion.div variants={item}>
          <Card className="border-[var(--mopo-accent)]/20">
            <CardHeader>
              <CardTitle className="flex items-center gap-2">
                <Award className="h-5 w-5 text-[var(--mopo-accent)]" />
                Winners
              </CardTitle>
            </CardHeader>
            <CardContent>
              <div className="flex flex-wrap gap-4">
                {winners.map((w: any, i: number) => (
                  <div key={i} className="flex items-center gap-3 rounded-[var(--radius-md)] border border-[var(--mopo-accent)]/20 bg-[var(--mopo-accent)]/5 p-3">
                    <Avatar name={w.name ?? w.userName ?? "Winner"} size="md" />
                    <div>
                      <p className="text-sm font-bold text-[var(--mopo-text-primary)]">{w.name ?? w.userName}</p>
                      <p className="text-xs text-[var(--mopo-accent)]">{campaign.prizeDescription ?? "Prize Winner"}</p>
                    </div>
                  </div>
                ))}
              </div>
            </CardContent>
          </Card>
        </motion.div>
      )}

      {/* Participants */}
      <motion.div variants={item}>
        <Card>
          <CardHeader>
            <CardTitle className="flex items-center gap-2">
              <Users className="h-5 w-5 text-[var(--mopo-primary)]" />
              Participants
            </CardTitle>
          </CardHeader>
          <CardContent>
            {participants.length > 0 ? (
              <DataTable columns={participantColumns} data={participants} />
            ) : (
              <p className="py-8 text-center text-sm text-[var(--mopo-muted)]">No participants yet.</p>
            )}
          </CardContent>
        </Card>
      </motion.div>
    </motion.div>
  );
}
