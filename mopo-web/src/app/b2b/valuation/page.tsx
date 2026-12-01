"use client";

import { useState } from "react";
import { useMutation, useQuery } from "@tanstack/react-query";
import { motion } from "framer-motion";
import {
  DollarSign, Calculator, Star, TrendingUp, Award,
  Film, BarChart3, Sparkles, FileText,
} from "lucide-react";
import { BarChart, Bar, XAxis, YAxis, CartesianGrid, Tooltip, ResponsiveContainer, Legend } from "recharts";
import { api } from "@/lib/api";
import type { ApiResponse } from "@/lib/types";
import { Card, CardHeader, CardTitle, CardContent, CardDescription } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Skeleton } from "@/components/ui/skeleton";
import { DataTable } from "@/components/ui/data-table";
import { FeatureGuide } from "@/components/feature-guide";

const container = { hidden: { opacity: 0 }, show: { opacity: 1, transition: { staggerChildren: 0.06 } } };
const item = { hidden: { opacity: 0, y: 20 }, show: { opacity: 1, y: 0 } };

const chartTooltipStyle = {
  contentStyle: {
    backgroundColor: "var(--mopo-modal-bg)",
    border: "1px solid var(--mopo-border)",
    borderRadius: "var(--radius-md)",
    color: "var(--mopo-text-primary)",
    fontSize: 13,
  },
};

const genreOptions = ["Action", "Comedy", "Drama", "Horror", "Sci-Fi", "Thriller", "Romance", "Animation", "Documentary"];

export default function ValuationPage() {
  const [genre, setGenre] = useState("Drama");
  const [runtime, setRuntime] = useState("120");
  const [releaseYear, setReleaseYear] = useState("2025");
  const [imdbId, setImdbId] = useState("");

  const [dealTermYears, setDealTermYears] = useState("5");
  const [dealTerritory, setDealTerritory] = useState("North America");
  const [dealAmount, setDealAmount] = useState("");
  const [dealPlatform, setDealPlatform] = useState("");

  const valuationMutation = useMutation({
    mutationFn: () =>
      api.post<ApiResponse<any>>("/api/v1/valuation/calculate", {
        genre,
        runtimeMinutes: Number(runtime),
        releaseYear: Number(releaseYear),
        imdbId: imdbId || undefined,
      }),
  });

  // The backend grades a deal against a film (filmMetadataId from a
  // calculated valuation), not against free-text terms — the old
  // {terms, amount, platform} body was rejected with a 400 (Phase 2, WS3).
  const filmMetadataId = valuationMutation.data?.data?.results?.[0]?.filmMetadataId;
  const dealMutation = useMutation({
    mutationFn: () =>
      api.post<ApiResponse<any>>("/api/v1/valuation/grade-deal", {
        filmMetadataId,
        platform: dealPlatform,
        offerAmount: Number(dealAmount),
        termYears: Number(dealTermYears),
        territory: dealTerritory,
      }),
  });

  const { data: historyData, isLoading: loadingHistory } = useQuery({
    queryKey: ["deal-history"],
    queryFn: () => api.get<ApiResponse<any[]>>("/api/v1/valuation/history"),
  });

  const valuation = valuationMutation.data?.data;
  const dealGrade = dealMutation.data?.data;
  const history = historyData?.data ?? [];

  // The backend returns `results[]` (one row per platform), not a
  // platformBreakdown object — the chart reads these fields directly.
  const platformData = valuation?.results ?? [];

  const historyColumns = [
    { key: "createdAt", header: "Date", render: (r: any) => r.createdAt ? new Date(r.createdAt).toLocaleDateString() : "—" },
    { key: "platform", header: "Platform" },
    { key: "territory", header: "Territory" },
    { key: "offerAmount", header: "Offer", render: (r: any) => `$${(r.offerAmount ?? 0).toLocaleString()}` },
    { key: "dealGrade", header: "Grade", render: (r: any) => (
      <Badge variant={r.dealGrade === "A" || r.dealGrade === "A+" ? "success" : r.dealGrade === "B" ? "accent" : "warning"}>
        {r.dealGrade}
      </Badge>
    )},
  ];

  return (
    <motion.div variants={container} initial="hidden" animate="show" className="space-y-8">
      {/* Feature Guide */}
      <FeatureGuide
        featureId="film-valuation"
        title="Film Valuation"
        description="Estimate your film's market value across platforms and grade distribution deals. Enter film details like genre, runtime, and IMDB ID to get valuation estimates and deal scoring across different platforms."
      />

      <motion.div variants={item}>
        <h1 className="text-3xl font-extrabold tracking-tight">
          <DollarSign className="mr-2 inline h-8 w-8 text-emerald-400" />
          Film Valuation
        </h1>
        <p className="mt-1 text-[var(--mopo-text-secondary)]">AI-powered film valuation and deal grading tools.</p>
      </motion.div>

      <div className="grid gap-6 lg:grid-cols-2">
        {/* Valuation Calculator */}
        <motion.div variants={item}>
          <Card>
            <CardHeader>
              <CardTitle className="flex items-center gap-2">
                <Calculator className="h-5 w-5 text-[var(--mopo-primary)]" />
                Valuation Calculator
              </CardTitle>
              <CardDescription>Estimate your film&apos;s market value across platforms.</CardDescription>
            </CardHeader>
            <CardContent className="space-y-4">
              <div className="space-y-2">
                <label className="text-sm font-medium text-[var(--mopo-text-primary)]">Genre</label>
                <select
                  value={genre}
                  onChange={(e) => setGenre(e.target.value)}
                  className="flex h-10 w-full rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] px-4 text-sm text-[var(--mopo-text-primary)] focus:border-[var(--mopo-primary)] focus:outline-none"
                >
                  {genreOptions.map((g) => <option key={g} value={g}>{g}</option>)}
                </select>
              </div>
              <div className="grid gap-4 sm:grid-cols-2">
                <div className="space-y-2">
                  <label className="text-sm font-medium text-[var(--mopo-text-primary)]">Runtime (min)</label>
                  <Input type="number" value={runtime} onChange={(e) => setRuntime(e.target.value)} min={1} />
                </div>
                <div className="space-y-2">
                  <label className="text-sm font-medium text-[var(--mopo-text-primary)]">Release Year</label>
                  <Input type="number" value={releaseYear} onChange={(e) => setReleaseYear(e.target.value)} />
                </div>
              </div>
              <div className="space-y-2">
                <label className="text-sm font-medium text-[var(--mopo-text-primary)]">IMDB ID (optional)</label>
                <Input value={imdbId} onChange={(e) => setImdbId(e.target.value)} placeholder="tt1234567" />
              </div>
              <Button onClick={() => valuationMutation.mutate()} loading={valuationMutation.isPending} className="w-full">
                <Sparkles className="h-4 w-4" /> Calculate Valuation
              </Button>
              {valuationMutation.isError && (
                <div className="rounded-lg bg-red-500/10 border border-red-500/20 px-3 py-2 text-xs text-red-400">
                  {(valuationMutation.error as Error)?.message || 'Something went wrong. Please check the backend is running on port 8081'}
                </div>
              )}
            </CardContent>
          </Card>
        </motion.div>

        {/* Deal Grader */}
        <motion.div variants={item}>
          <Card>
            <CardHeader>
              <CardTitle className="flex items-center gap-2">
                <Award className="h-5 w-5 text-[var(--mopo-accent)]" />
                Deal Grader
              </CardTitle>
              <CardDescription>Get an AI-powered grade for your distribution deal.</CardDescription>
            </CardHeader>
            <CardContent className="space-y-4">
              <div className="space-y-2">
                <label className="text-sm font-medium text-[var(--mopo-text-primary)]">Platform</label>
                <Input value={dealPlatform} onChange={(e) => setDealPlatform(e.target.value)} placeholder="Netflix, Amazon, etc." />
              </div>
              <div className="space-y-2">
                <label className="text-sm font-medium text-[var(--mopo-text-primary)]">Deal Amount ($)</label>
                <Input type="number" value={dealAmount} onChange={(e) => setDealAmount(e.target.value)} placeholder="500000" />
              </div>
              <div className="grid gap-4 sm:grid-cols-2">
                <div className="space-y-2">
                  <label className="text-sm font-medium text-[var(--mopo-text-primary)]">Term (years)</label>
                  <Input type="number" value={dealTermYears} onChange={(e) => setDealTermYears(e.target.value)} min={1} />
                </div>
                <div className="space-y-2">
                  <label className="text-sm font-medium text-[var(--mopo-text-primary)]">Territory</label>
                  <Input value={dealTerritory} onChange={(e) => setDealTerritory(e.target.value)} placeholder="North America" />
                </div>
              </div>
              {!filmMetadataId && (
                <p className="text-xs text-[var(--mopo-muted)]">Calculate a valuation first — the deal is graded against that film.</p>
              )}
              <Button onClick={() => dealMutation.mutate()} loading={dealMutation.isPending} disabled={!filmMetadataId} className="w-full" variant="secondary">
                <Award className="h-4 w-4" /> Grade Deal
              </Button>
              {dealMutation.isError && (
                <p className="text-sm text-red-400">{(dealMutation.error as Error).message}</p>
              )}
            </CardContent>
          </Card>
        </motion.div>
      </div>

      {/* Results Row */}
      <div className="grid gap-6 lg:grid-cols-2">
        {/* Valuation Results */}
        {valuation && (
          <motion.div variants={item}>
            <Card>
              <CardHeader>
                <CardTitle className="flex items-center gap-2">
                  <BarChart3 className="h-5 w-5 text-emerald-400" />
                  Platform Breakdown
                </CardTitle>
              </CardHeader>
              <CardContent>
                {platformData.length > 0 ? (
                  <ResponsiveContainer width="100%" height={280}>
                    <BarChart data={platformData}>
                      <CartesianGrid strokeDasharray="3 3" stroke="var(--mopo-border)" />
                      <XAxis dataKey="platform" stroke="var(--mopo-muted)" fontSize={12} />
                      <YAxis stroke="var(--mopo-muted)" fontSize={12} tickFormatter={(v) => `$${(v / 1000).toFixed(0)}k`} />
                      <Tooltip {...chartTooltipStyle} />
                      <Legend />
                      <Bar dataKey="minValue" name="Min Value" fill="var(--mopo-primary)" radius={[4, 4, 0, 0]} />
                      <Bar dataKey="maxValue" name="Max Value" fill="var(--mopo-accent)" radius={[4, 4, 0, 0]} />
                    </BarChart>
                  </ResponsiveContainer>
                ) : (
                  <div className="space-y-3 py-4">
                    <div className="text-center">
                      <p className="text-3xl font-extrabold text-emerald-400">
                        ${platformData.reduce((sum: number, r: any) => sum + (Number(r.maxValue) || 0), 0).toLocaleString()}
                      </p>
                      <p className="text-sm text-[var(--mopo-muted)]">Total Estimated Value (max across platforms)</p>
                    </div>
                    {valuation.aiSummary && (
                      <p className="text-sm text-[var(--mopo-text-secondary)] mt-4">{valuation.aiSummary}</p>
                    )}
                  </div>
                )}
              </CardContent>
            </Card>
          </motion.div>
        )}

        {/* Deal Grade Results */}
        {dealGrade && (
          <motion.div variants={item}>
            <Card>
              <CardHeader>
                <CardTitle className="flex items-center gap-2">
                  <Award className="h-5 w-5 text-[var(--mopo-accent)]" />
                  Deal Grade
                </CardTitle>
              </CardHeader>
              <CardContent className="space-y-4">
                <div className="flex items-center justify-center gap-4">
                  <div
                    className="flex h-24 w-24 items-center justify-center rounded-full text-4xl font-extrabold"
                    style={{
                      backgroundColor: `color-mix(in srgb, ${dealGrade.gradeColor ?? (dealGrade.dealGrade?.startsWith("A") ? "#10b981" : dealGrade.dealGrade === "B" ? "var(--mopo-accent)" : "#ef4444")} 20%, transparent)`,
                      color: dealGrade.gradeColor ?? (dealGrade.dealGrade?.startsWith("A") ? "#10b981" : dealGrade.dealGrade === "B" ? "var(--mopo-accent)" : "#ef4444"),
                    }}
                  >
                    {dealGrade.dealGrade}
                  </div>
                  <div>
                    <p className="text-lg font-bold text-[var(--mopo-text-primary)]">{dealGrade.gradeDescription ?? "Deal Assessment"}</p>
                  </div>
                </div>
                {dealGrade.aiInsights && (
                  <div className="rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-white/5 p-4">
                    <div className="flex items-start gap-2">
                      <Sparkles className="h-4 w-4 mt-0.5 text-[var(--mopo-accent)]" />
                      <p className="text-sm text-[var(--mopo-text-secondary)]">{dealGrade.aiInsights}</p>
                    </div>
                  </div>
                )}
              </CardContent>
            </Card>
          </motion.div>
        )}
      </div>

      {/* Deal History */}
      <motion.div variants={item}>
        <Card>
          <CardHeader>
            <CardTitle className="flex items-center gap-2">
              <FileText className="h-5 w-5 text-[var(--mopo-muted)]" />
              Deal History
            </CardTitle>
          </CardHeader>
          <CardContent>
            {loadingHistory ? (
              <Skeleton className="h-48" />
            ) : history.length > 0 ? (
              <DataTable columns={historyColumns} data={history} />
            ) : (
              <p className="py-8 text-center text-sm text-[var(--mopo-muted)]">No valuation history yet. Run a calculation to get started.</p>
            )}
          </CardContent>
        </Card>
      </motion.div>
    </motion.div>
  );
}
