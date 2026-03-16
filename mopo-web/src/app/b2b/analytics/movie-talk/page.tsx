"use client";

import { useState } from "react";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { motion } from "framer-motion";
import {
  MessageSquare, RefreshCw, Star, ThumbsUp, ThumbsDown,
  Minus, Hash, Heart, Share2, TrendingUp,
} from "lucide-react";
import { PieChart, Pie, Cell, ResponsiveContainer, Tooltip, BarChart, Bar, XAxis, YAxis, CartesianGrid } from "recharts";
import { api } from "@/lib/api";
import type { ApiResponse } from "@/lib/types";
import { StatCard } from "@/components/ui/stat-card";
import { Card, CardHeader, CardTitle, CardContent } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Skeleton } from "@/components/ui/skeleton";

const container = { hidden: { opacity: 0 }, show: { opacity: 1, transition: { staggerChildren: 0.06 } } };
const item = { hidden: { opacity: 0, y: 20 }, show: { opacity: 1, y: 0 } };

const SENTIMENT_COLORS = ["#10b981", "#6b7280", "#ef4444"];

const chartTooltipStyle = {
  contentStyle: {
    backgroundColor: "var(--mopo-modal-bg)",
    border: "1px solid var(--mopo-border)",
    borderRadius: "var(--radius-md)",
    color: "var(--mopo-text-primary)",
    fontSize: 13,
  },
};

export default function MovieTalkPage() {
  const [movieId, setMovieId] = useState("1");
  const queryClient = useQueryClient();

  const { data: moviesData } = useQuery({
    queryKey: ["movie-list"],
    queryFn: () => api.get<ApiResponse<any[]>>("/api/v1/analytics/movies/search", { params: { query: "" } }),
  });

  const { data, isLoading } = useQuery({
    queryKey: ["movie-talk", movieId],
    queryFn: () => api.get<ApiResponse<any>>(`/api/v1/analytics/movie-talk/${movieId}`),
    enabled: !!movieId,
  });

  const refreshMutation = useMutation({
    mutationFn: () => api.post<ApiResponse<any>>(`/api/v1/analytics/movie-talk/${movieId}/refresh`),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["movie-talk", movieId] }),
  });

  const talk = data?.data;
  const movies = moviesData?.data ?? [];

  const sentimentData = [
    { name: "Positive", value: talk?.positivePercent ?? 60 },
    { name: "Neutral", value: talk?.neutralPercent ?? 25 },
    { name: "Negative", value: talk?.negativePercent ?? 15 },
  ];

  const ratingSources = talk?.ratings ?? [
    { source: "TMDB", rating: talk?.tmdbRating ?? 0 },
    { source: "IMDB", rating: talk?.imdbRating ?? 0 },
    { source: "Audience", rating: talk?.audienceRating ?? 0 },
  ];

  return (
    <motion.div variants={container} initial="hidden" animate="show" className="space-y-8">
      <motion.div variants={item} className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-3xl font-extrabold tracking-tight">
            <MessageSquare className="mr-2 inline h-8 w-8 text-purple-400" />
            Movie Talk
          </h1>
          <p className="mt-1 text-[var(--mopo-text-secondary)]">Social sentiment, audience buzz, and engagement analytics.</p>
        </div>
        <div className="flex items-center gap-3">
          <select
            value={movieId}
            onChange={(e) => setMovieId(e.target.value)}
            className="h-10 rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] px-4 text-sm text-[var(--mopo-text-primary)] focus:border-[var(--mopo-primary)] focus:outline-none"
          >
            {movies.length === 0 && <option value="1">Select Movie</option>}
            {movies.map((m: any) => (
              <option key={m.id} value={m.id}>{m.title}</option>
            ))}
          </select>
          <Button onClick={() => refreshMutation.mutate()} loading={refreshMutation.isPending}>
            <RefreshCw className="h-4 w-4" />
            Refresh
          </Button>
        </div>
      </motion.div>

      {/* Social Engagement Stats */}
      {isLoading ? (
        <div className="grid gap-4 sm:grid-cols-4">
          {Array.from({ length: 4 }).map((_, i) => <Skeleton key={i} className="h-36 rounded-[var(--radius-lg)]" />)}
        </div>
      ) : (
        <motion.div variants={item} className="grid gap-4 sm:grid-cols-4">
          <StatCard icon={Hash} label="Mentions" value={(talk?.mentions ?? 0).toLocaleString()} iconColor="#3b82f6" />
          <StatCard icon={Heart} label="Likes" value={(talk?.likes ?? 0).toLocaleString()} iconColor="#ef4444" />
          <StatCard icon={Share2} label="Shares" value={(talk?.retweets ?? talk?.shares ?? 0).toLocaleString()} iconColor="#10b981" />
          <StatCard icon={TrendingUp} label="Engagement Rate" value={`${talk?.engagementRate ?? 0}%`} iconColor="var(--mopo-accent)" />
        </motion.div>
      )}

      <div className="grid gap-6 lg:grid-cols-2">
        {/* Sentiment Gauge */}
        <motion.div variants={item}>
          <Card>
            <CardHeader>
              <CardTitle>Sentiment Analysis</CardTitle>
            </CardHeader>
            <CardContent>
              {isLoading ? (
                <Skeleton className="h-64" />
              ) : (
                <div className="flex flex-col items-center">
                  <ResponsiveContainer width="100%" height={220}>
                    <PieChart>
                      <Pie
                        data={sentimentData}
                        cx="50%"
                        cy="50%"
                        innerRadius={60}
                        outerRadius={90}
                        paddingAngle={3}
                        dataKey="value"
                      >
                        {sentimentData.map((_, index) => (
                          <Cell key={index} fill={SENTIMENT_COLORS[index]} />
                        ))}
                      </Pie>
                      <Tooltip {...chartTooltipStyle} />
                    </PieChart>
                  </ResponsiveContainer>
                  <div className="flex gap-6 mt-2">
                    {sentimentData.map((entry, i) => (
                      <div key={entry.name} className="flex items-center gap-2 text-sm">
                        <div className="h-3 w-3 rounded-full" style={{ backgroundColor: SENTIMENT_COLORS[i] }} />
                        <span className="text-[var(--mopo-text-secondary)]">{entry.name}</span>
                        <span className="font-bold text-[var(--mopo-text-primary)]">{entry.value}%</span>
                      </div>
                    ))}
                  </div>
                </div>
              )}
            </CardContent>
          </Card>
        </motion.div>

        {/* Ratings */}
        <motion.div variants={item}>
          <Card>
            <CardHeader>
              <CardTitle className="flex items-center gap-2">
                <Star className="h-5 w-5 text-[var(--mopo-accent)]" />
                Rating Aggregation
              </CardTitle>
            </CardHeader>
            <CardContent>
              {isLoading ? (
                <Skeleton className="h-64" />
              ) : (
                <ResponsiveContainer width="100%" height={240}>
                  <BarChart data={ratingSources} layout="vertical">
                    <CartesianGrid strokeDasharray="3 3" stroke="var(--mopo-border)" />
                    <XAxis type="number" domain={[0, 10]} stroke="var(--mopo-muted)" fontSize={12} />
                    <YAxis dataKey="source" type="category" stroke="var(--mopo-muted)" fontSize={12} width={80} />
                    <Tooltip {...chartTooltipStyle} />
                    <Bar dataKey="rating" fill="var(--mopo-accent)" radius={[0, 6, 6, 0]} barSize={24} />
                  </BarChart>
                </ResponsiveContainer>
              )}
            </CardContent>
          </Card>
        </motion.div>
      </div>

      {/* Key Themes */}
      <motion.div variants={item}>
        <Card>
          <CardHeader>
            <CardTitle>Key Themes</CardTitle>
          </CardHeader>
          <CardContent>
            {isLoading ? (
              <div className="flex gap-2">
                {Array.from({ length: 6 }).map((_, i) => <Skeleton key={i} className="h-8 w-24 rounded-full" />)}
              </div>
            ) : (
              <div className="flex flex-wrap gap-2">
                {(talk?.themes ?? talk?.keyThemes ?? ["cinematography", "acting", "story", "music", "visuals"]).map((theme: string, i: number) => (
                  <Badge key={i} variant={i % 3 === 0 ? "accent" : i % 3 === 1 ? "success" : "secondary"} className="text-sm px-4 py-1.5">
                    {theme}
                  </Badge>
                ))}
                {(talk?.themes ?? talk?.keyThemes ?? []).length === 0 && (
                  <p className="text-sm text-[var(--mopo-muted)]">No key themes detected yet. Refresh to pull latest data.</p>
                )}
              </div>
            )}
          </CardContent>
        </Card>
      </motion.div>
    </motion.div>
  );
}
