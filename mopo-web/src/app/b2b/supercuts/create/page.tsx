"use client";

import { useState } from "react";
import { useMutation, useQuery } from "@tanstack/react-query";
import { useRouter } from "next/navigation";
import { motion } from "framer-motion";
import {
  Scissors, Link2, Type, Clock, Megaphone,
  Sparkles, ArrowLeft, Send, Film, Lightbulb,
} from "lucide-react";
import { api } from "@/lib/api";
import type { ApiResponse, Promotion } from "@/lib/types";
import { Card, CardHeader, CardTitle, CardContent, CardDescription } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import Link from "next/link";

const container = { hidden: { opacity: 0 }, show: { opacity: 1, transition: { staggerChildren: 0.06 } } };
const item = { hidden: { opacity: 0, y: 20 }, show: { opacity: 1, y: 0 } };

interface ClipSuggestion {
  startTime: number;
  endTime: number;
  description: string;
  confidence: number;
}

export default function CreateSupercutPage() {
  const router = useRouter();
  const [videoUrl, setVideoUrl] = useState("");
  const [title, setTitle] = useState("");
  const [startTime, setStartTime] = useState("");
  const [endTime, setEndTime] = useState("");
  const [promotionId, setPromotionId] = useState<string>("");
  const [suggestions, setSuggestions] = useState<ClipSuggestion[]>([]);

  const { data: promotionsData } = useQuery({
    queryKey: ["promotions"],
    queryFn: () => api.get<ApiResponse<Promotion[]>>("/api/v1/promotions"),
  });

  const analyzeMutation = useMutation({
    mutationFn: () => api.post<ApiResponse<ClipSuggestion[]>>("/api/v1/supercuts/analyze", { videoUrl }),
    onSuccess: (data) => setSuggestions(data.data ?? []),
  });

  const createMutation = useMutation({
    mutationFn: () =>
      api.post<ApiResponse<any>>("/api/v1/supercuts", {
        title,
        sourceVideoUrl: videoUrl,
        startTimeSeconds: startTime ? Number(startTime) : undefined,
        endTimeSeconds: endTime ? Number(endTime) : undefined,
        promotionId: promotionId ? Number(promotionId) : undefined,
      }),
    onSuccess: () => router.push("/b2b/supercuts"),
  });

  const promotions = promotionsData?.data ?? [];

  const applySuggestion = (s: ClipSuggestion) => {
    setStartTime(String(s.startTime));
    setEndTime(String(s.endTime));
  };

  const formatTime = (seconds: number) => {
    const m = Math.floor(seconds / 60);
    const s = seconds % 60;
    return `${m}:${String(s).padStart(2, "0")}`;
  };

  return (
    <motion.div variants={container} initial="hidden" animate="show" className="space-y-8 max-w-3xl">
      {/* Header */}
      <motion.div variants={item}>
        <Link href="/b2b/supercuts" className="inline-flex items-center gap-2 text-sm text-[var(--mopo-muted)] hover:text-[var(--mopo-text-primary)] mb-4 transition-colors">
          <ArrowLeft className="h-4 w-4" /> Back to Supercuts
        </Link>
        <h1 className="text-3xl font-extrabold tracking-tight">
          <Scissors className="mr-2 inline h-8 w-8 text-[var(--mopo-primary)]" />
          Create Supercut
        </h1>
        <p className="mt-1 text-[var(--mopo-text-secondary)]">Generate AI-powered clips from your video content.</p>
      </motion.div>

      {/* Form */}
      <motion.div variants={item}>
        <Card>
          <CardHeader>
            <CardTitle>Video Details</CardTitle>
            <CardDescription>Provide the video source and clip parameters.</CardDescription>
          </CardHeader>
          <CardContent className="space-y-5">
            {/* Video URL */}
            <div className="space-y-2">
              <label className="text-sm font-medium text-[var(--mopo-text-primary)] flex items-center gap-2">
                <Link2 className="h-4 w-4 text-[var(--mopo-muted)]" /> Video URL
              </label>
              <Input
                value={videoUrl}
                onChange={(e) => setVideoUrl(e.target.value)}
                placeholder="https://example.com/video.mp4"
              />
            </div>

            {/* Title */}
            <div className="space-y-2">
              <label className="text-sm font-medium text-[var(--mopo-text-primary)] flex items-center gap-2">
                <Type className="h-4 w-4 text-[var(--mopo-muted)]" /> Title
              </label>
              <Input
                value={title}
                onChange={(e) => setTitle(e.target.value)}
                placeholder="My supercut title"
              />
            </div>

            {/* Time Range */}
            <div className="grid gap-4 sm:grid-cols-2">
              <div className="space-y-2">
                <label className="text-sm font-medium text-[var(--mopo-text-primary)] flex items-center gap-2">
                  <Clock className="h-4 w-4 text-[var(--mopo-muted)]" /> Start Time (seconds)
                </label>
                <Input
                  type="number"
                  value={startTime}
                  onChange={(e) => setStartTime(e.target.value)}
                  placeholder="0"
                  min={0}
                />
              </div>
              <div className="space-y-2">
                <label className="text-sm font-medium text-[var(--mopo-text-primary)] flex items-center gap-2">
                  <Clock className="h-4 w-4 text-[var(--mopo-muted)]" /> End Time (seconds)
                </label>
                <Input
                  type="number"
                  value={endTime}
                  onChange={(e) => setEndTime(e.target.value)}
                  placeholder="60"
                  min={0}
                />
              </div>
            </div>

            {/* Promotion Selector */}
            <div className="space-y-2">
              <label className="text-sm font-medium text-[var(--mopo-text-primary)] flex items-center gap-2">
                <Megaphone className="h-4 w-4 text-[var(--mopo-muted)]" /> Promotion (optional)
              </label>
              <select
                value={promotionId}
                onChange={(e) => setPromotionId(e.target.value)}
                className="flex h-10 w-full rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] px-4 text-sm text-[var(--mopo-text-primary)] focus:border-[var(--mopo-primary)] focus:outline-none"
              >
                <option value="">None</option>
                {promotions.map((p) => (
                  <option key={p.id} value={p.id}>{p.title}</option>
                ))}
              </select>
            </div>

            {/* Actions */}
            <div className="flex gap-3 pt-4">
              <Button
                variant="secondary"
                onClick={() => analyzeMutation.mutate()}
                loading={analyzeMutation.isPending}
                disabled={!videoUrl}
              >
                <Sparkles className="h-4 w-4" />
                Analyze for Clips
              </Button>
              <Button
                onClick={() => createMutation.mutate()}
                loading={createMutation.isPending}
                disabled={!videoUrl || !title}
              >
                <Send className="h-4 w-4" />
                Create Supercut
              </Button>
            </div>

            {createMutation.isError && (
              <p className="text-sm text-red-400">{(createMutation.error as Error).message}</p>
            )}
          </CardContent>
        </Card>
      </motion.div>

      {/* AI Suggestions */}
      {suggestions.length > 0 && (
        <motion.div variants={item}>
          <Card>
            <CardHeader>
              <CardTitle className="flex items-center gap-2">
                <Lightbulb className="h-5 w-5 text-[var(--mopo-accent)]" />
                AI Clip Suggestions
              </CardTitle>
              <CardDescription>Click a suggestion to apply its time range.</CardDescription>
            </CardHeader>
            <CardContent className="space-y-3">
              {suggestions.map((s, i) => (
                <button
                  key={i}
                  onClick={() => applySuggestion(s)}
                  className="w-full rounded-[var(--radius-md)] border border-[var(--mopo-border)] p-4 text-left transition-colors hover:border-[var(--mopo-primary)]/40 hover:bg-white/5"
                >
                  <div className="flex items-center justify-between mb-1">
                    <span className="text-sm font-semibold text-[var(--mopo-text-primary)]">
                      {formatTime(s.startTime)} &ndash; {formatTime(s.endTime)}
                    </span>
                    <Badge variant="accent">{s.confidence}% confidence</Badge>
                  </div>
                  <p className="text-sm text-[var(--mopo-text-secondary)]">{s.description}</p>
                </button>
              ))}
            </CardContent>
          </Card>
        </motion.div>
      )}
    </motion.div>
  );
}
