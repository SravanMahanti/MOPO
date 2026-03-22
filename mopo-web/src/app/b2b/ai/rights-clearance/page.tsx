"use client";

import { useState } from "react";
import { useQuery, useMutation } from "@tanstack/react-query";
import { motion, AnimatePresence } from "framer-motion";
import Link from "next/link";
import {
  Brain, Sparkles, ArrowLeft, Shield, AlertTriangle,
  CheckCircle2, XCircle, Clock, FileText, Globe2,
  Music, Users, Film, Scale, Loader2, ChevronRight,
  Lock, AlertOctagon, Info, TrendingUp, MapPin,
} from "lucide-react";
import { api } from "@/lib/api";
import type { ApiResponse } from "@/lib/types";
import { Card, CardHeader, CardTitle, CardContent, CardDescription } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Skeleton } from "@/components/ui/skeleton";
import { FeatureGuide } from "@/components/feature-guide";

const container = { hidden: { opacity: 0 }, show: { opacity: 1, transition: { staggerChildren: 0.06 } } };
const item = { hidden: { opacity: 0, y: 20 }, show: { opacity: 1, y: 0 } };

const territories = [
  { id: "north_america", label: "North America", icon: "🇺🇸" },
  { id: "europe", label: "Europe", icon: "🇪🇺" },
  { id: "uk", label: "United Kingdom", icon: "🇬🇧" },
  { id: "asia_pacific", label: "Asia Pacific", icon: "🌏" },
  { id: "latin_america", label: "Latin America", icon: "🌎" },
  { id: "middle_east", label: "Middle East", icon: "🌍" },
  { id: "africa", label: "Africa", icon: "🌍" },
  { id: "global", label: "Global (All)", icon: "🌐" },
];

const rightsTypes = [
  { id: "theatrical", label: "Theatrical", icon: Film },
  { id: "streaming", label: "Streaming/SVOD", icon: Globe2 },
  { id: "television", label: "Television/AVOD", icon: TrendingUp },
  { id: "music", label: "Music Licensing", icon: Music },
  { id: "talent", label: "Talent Contracts", icon: Users },
  { id: "distribution", label: "Distribution", icon: MapPin },
];

function ScoreRing({ score, size = 120 }: { score: number; size?: number }) {
  const radius = (size - 12) / 2;
  const circumference = 2 * Math.PI * radius;
  const offset = circumference - (score / 100) * circumference;
  const color = score >= 80 ? "#10b981" : score >= 60 ? "#f59e0b" : score >= 40 ? "#f97316" : "#ef4444";

  return (
    <div className="relative" style={{ width: size, height: size }}>
      <svg width={size} height={size} className="-rotate-90">
        <circle cx={size / 2} cy={size / 2} r={radius} stroke="rgba(255,255,255,0.1)" strokeWidth="6" fill="none" />
        <motion.circle
          cx={size / 2} cy={size / 2} r={radius}
          stroke={color} strokeWidth="6" fill="none" strokeLinecap="round"
          initial={{ strokeDashoffset: circumference }}
          animate={{ strokeDashoffset: offset }}
          transition={{ duration: 1.2, ease: "easeOut" }}
          strokeDasharray={circumference}
        />
      </svg>
      <div className="absolute inset-0 flex flex-col items-center justify-center">
        <span className="text-3xl font-extrabold" style={{ color }}>{score}</span>
        <span className="text-[10px] font-medium text-[var(--mopo-muted)]">/ 100</span>
      </div>
    </div>
  );
}

function RiskBadge({ level }: { level: string }) {
  const config: Record<string, { color: string; icon: typeof CheckCircle2; label: string }> = {
    LOW: { color: "#10b981", icon: CheckCircle2, label: "Low Risk" },
    MEDIUM: { color: "#f59e0b", icon: AlertTriangle, label: "Medium Risk" },
    HIGH: { color: "#f97316", icon: AlertOctagon, label: "High Risk" },
    CRITICAL: { color: "#ef4444", icon: XCircle, label: "Critical" },
  };
  const c = config[level] || config.MEDIUM;
  const Icon = c.icon;
  return (
    <div className="flex items-center gap-2 rounded-full px-3 py-1.5" style={{ backgroundColor: `color-mix(in srgb, ${c.color} 15%, transparent)` }}>
      <Icon className="h-4 w-4" style={{ color: c.color }} />
      <span className="text-sm font-semibold" style={{ color: c.color }}>{c.label}</span>
    </div>
  );
}

export default function RightsClearancePage() {
  const [movieId, setMovieId] = useState("");
  const [movieSearch, setMovieSearch] = useState("");
  const [selectedTerritories, setSelectedTerritories] = useState<string[]>([]);
  const [selectedRights, setSelectedRights] = useState<string[]>([]);

  const { data: movies, error: moviesError } = useQuery({
    queryKey: ["movie-search", movieSearch],
    queryFn: () =>
      api.get<ApiResponse<any[]>>("/api/v1/analytics/movies/search", { params: { query: movieSearch } }),
    enabled: movieSearch.length >= 2,
  });

  const { data: history, refetch: refetchHistory } = useQuery({
    queryKey: ["rights-clearance-history"],
    queryFn: () => api.get<ApiResponse<any[]>>("/api/v1/rights-clearance/history"),
  });

  const analyzeMutation = useMutation({
    mutationFn: (body: any) => api.post<ApiResponse<any>>("/api/v1/rights-clearance/analyze", body),
    onSuccess: () => refetchHistory(),
  });

  const toggleTerritory = (id: string) => {
    if (id === "global") {
      setSelectedTerritories(selectedTerritories.includes("global") ? [] : ["global"]);
    } else {
      setSelectedTerritories((prev) =>
        prev.filter((t) => t !== "global").includes(id) ? prev.filter((t) => t !== id) : [...prev.filter((t) => t !== "global"), id]
      );
    }
  };

  const toggleRight = (id: string) => {
    setSelectedRights((prev) => prev.includes(id) ? prev.filter((r) => r !== id) : [...prev, id]);
  };

  const canAnalyze = movieId && selectedTerritories.length > 0 && selectedRights.length > 0;

  const handleAnalyze = () => {
    if (!canAnalyze) return;
    analyzeMutation.mutate({
      movieId: Number(movieId),
      territories: selectedTerritories,
      rightsTypes: selectedRights,
    });
  };

  const result = analyzeMutation.data?.data;

  return (
    <motion.div variants={container} initial="hidden" animate="show" className="space-y-8">
      {/* Feature Guide */}
      <FeatureGuide
        featureId="rights-clearance"
        title="AI Rights Clearance Engine"
        description="Select a film and territories to analyze chain of title, music licensing, and talent contracts. AI will score clearance readiness and provide a comprehensive rights analysis with recommendations."
      />

      {/* Header */}
      <motion.div variants={item} className="flex items-start justify-between">
        <div>
          <div className="flex items-center gap-2 text-sm text-[var(--mopo-muted)] mb-2">
            <Link href="/b2b/dashboard" className="hover:text-[var(--mopo-text-primary)] transition-colors">Dashboard</Link>
            <ChevronRight className="h-3 w-3" />
            <Sparkles className="h-3.5 w-3.5 text-[var(--mopo-primary)]" />
            <span className="text-[var(--mopo-primary)]">AI Studio</span>
            <ChevronRight className="h-3 w-3" />
            <span className="text-[var(--mopo-text-primary)]">Rights Clearance</span>
          </div>
          <h1 className="text-3xl font-extrabold tracking-tight flex items-center gap-3">
            <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-teal-500/15">
              <Brain className="h-5 w-5 text-teal-400" />
            </div>
            AI Rights Clearance Engine
          </h1>
          <p className="mt-2 text-[var(--mopo-text-secondary)] max-w-2xl">
            Analyze chain of title, territorial rights, music licensing, and talent contracts using AI.
            Get a comprehensive clearance score with actionable recommendations.
          </p>
        </div>
        <Badge className="bg-teal-500/15 text-teal-400 border-teal-500/30">
          <Lock className="h-3 w-3 mr-1" /> Confidential
        </Badge>
      </motion.div>

      {/* Analysis Form */}
      <motion.div variants={item}>
        <Card>
          <CardHeader>
            <CardTitle className="flex items-center gap-2">
              <Scale className="h-5 w-5 text-teal-400" />
              New Analysis
            </CardTitle>
            <CardDescription>Select a film and configure the scope of rights analysis</CardDescription>
          </CardHeader>
          <CardContent className="space-y-6">
            {/* Movie Search */}
            <div>
              <label className="block text-sm font-medium text-[var(--mopo-text-primary)] mb-2">Film Title</label>
              <div className="relative">
                <Film className="absolute left-3 top-1/2 -translate-y-1/2 h-4 w-4 text-[var(--mopo-muted)]" />
                <input
                  type="text"
                  placeholder="Search for a movie..."
                  value={movieSearch}
                  onChange={(e) => setMovieSearch(e.target.value)}
                  className="w-full h-11 rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] pl-10 pr-4 text-sm text-[var(--mopo-text-primary)] placeholder:text-[var(--mopo-muted)] focus:border-teal-400 focus:outline-none focus:ring-1 focus:ring-teal-400"
                />
              </div>
              {moviesError && movieSearch.length >= 2 && (
                <div className="mt-2 rounded-lg bg-red-500/10 border border-red-500/20 px-3 py-2 text-xs text-red-400">
                  Failed to search movies. Please check the backend is running on port 8081.
                </div>
              )}
              {movies?.data && movies.data.length > 0 && (
                <div className="mt-2 rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] max-h-40 overflow-y-auto">
                  {movies.data.slice(0, 8).map((m: any) => (
                    <button
                      key={m.id}
                      onClick={() => { setMovieId(String(m.id)); setMovieSearch(m.title); }}
                      className={`w-full flex items-center gap-3 px-4 py-2.5 text-left text-sm transition-colors hover:bg-white/5 ${String(m.id) === movieId ? "bg-teal-500/10 text-teal-400" : "text-[var(--mopo-text-primary)]"}`}
                    >
                      <Film className="h-4 w-4 shrink-0 text-[var(--mopo-muted)]" />
                      <span className="truncate">{m.title}</span>
                      {m.releaseDate && <span className="ml-auto text-xs text-[var(--mopo-muted)]">{m.releaseDate?.slice(0, 4)}</span>}
                    </button>
                  ))}
                </div>
              )}
            </div>

            {/* Territories */}
            <div>
              <label className="block text-sm font-medium text-[var(--mopo-text-primary)] mb-2">
                <Globe2 className="inline h-4 w-4 mr-1.5 text-teal-400" />
                Territories to Analyze
              </label>
              <div className="flex flex-wrap gap-2">
                {territories.map((t) => (
                  <button
                    key={t.id}
                    onClick={() => toggleTerritory(t.id)}
                    className={`flex items-center gap-1.5 rounded-full px-3 py-1.5 text-sm font-medium transition-all border ${
                      selectedTerritories.includes(t.id)
                        ? "bg-teal-500/15 border-teal-500/40 text-teal-400"
                        : "border-[var(--mopo-border)] text-[var(--mopo-text-secondary)] hover:border-teal-500/30 hover:text-[var(--mopo-text-primary)]"
                    }`}
                  >
                    <span>{t.icon}</span>
                    {t.label}
                  </button>
                ))}
              </div>
            </div>

            {/* Rights Types */}
            <div>
              <label className="block text-sm font-medium text-[var(--mopo-text-primary)] mb-2">
                <FileText className="inline h-4 w-4 mr-1.5 text-teal-400" />
                Rights Types to Check
              </label>
              <div className="grid grid-cols-2 sm:grid-cols-3 gap-2">
                {rightsTypes.map((r) => {
                  const Icon = r.icon;
                  const selected = selectedRights.includes(r.id);
                  return (
                    <button
                      key={r.id}
                      onClick={() => toggleRight(r.id)}
                      className={`flex items-center gap-2 rounded-lg px-4 py-3 text-sm font-medium transition-all border ${
                        selected
                          ? "bg-teal-500/15 border-teal-500/40 text-teal-400"
                          : "border-[var(--mopo-border)] text-[var(--mopo-text-secondary)] hover:border-teal-500/30"
                      }`}
                    >
                      <Icon className="h-4 w-4" />
                      {r.label}
                    </button>
                  );
                })}
              </div>
            </div>

            <Button
              onClick={handleAnalyze}
              disabled={!canAnalyze || analyzeMutation.isPending}
              className="w-full h-12 bg-teal-600 hover:bg-teal-500 text-white font-semibold"
            >
              {analyzeMutation.isPending ? (
                <>
                  <Loader2 className="h-4 w-4 mr-2 animate-spin" />
                  Analyzing Rights Chain...
                </>
              ) : (
                <>
                  <Brain className="h-4 w-4 mr-2" />
                  Analyze Rights Clearance
                </>
              )}
            </Button>

            {analyzeMutation.isError && (
              <div className="rounded-lg border border-red-500/30 bg-red-500/10 p-4 text-sm text-red-400">
                <AlertTriangle className="inline h-4 w-4 mr-2" />
                {analyzeMutation.error instanceof Error ? analyzeMutation.error.message : 'Something went wrong. Please check the backend is running on port 8081'}
              </div>
            )}
          </CardContent>
        </Card>
      </motion.div>

      {/* Results */}
      <AnimatePresence>
        {result && (
          <motion.div
            initial={{ opacity: 0, y: 30 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: -20 }}
            className="space-y-6"
          >
            {/* Score + Risk Overview */}
            <div className="grid gap-6 lg:grid-cols-3">
              <Card className="lg:col-span-1">
                <CardContent className="flex flex-col items-center justify-center py-8">
                  <p className="text-sm font-medium text-[var(--mopo-muted)] mb-4">Clearance Score</p>
                  <ScoreRing score={result.overallScore ?? 72} />
                  <div className="mt-4">
                    <RiskBadge level={result.riskLevel ?? "MEDIUM"} />
                  </div>
                </CardContent>
              </Card>

              <Card className="lg:col-span-2">
                <CardHeader>
                  <CardTitle className="flex items-center gap-2">
                    <Shield className="h-5 w-5 text-teal-400" />
                    Analysis Summary
                  </CardTitle>
                </CardHeader>
                <CardContent className="space-y-4">
                  <div className="grid grid-cols-2 gap-4">
                    <div className="rounded-lg border border-[var(--mopo-border)] p-4">
                      <p className="text-xs text-[var(--mopo-muted)] mb-1">Territories Analyzed</p>
                      <p className="text-lg font-bold text-[var(--mopo-text-primary)]">{result.territoriesAnalyzed ?? selectedTerritories.length}</p>
                    </div>
                    <div className="rounded-lg border border-[var(--mopo-border)] p-4">
                      <p className="text-xs text-[var(--mopo-muted)] mb-1">Rights Types Checked</p>
                      <p className="text-lg font-bold text-[var(--mopo-text-primary)]">{result.rightsTypesChecked ?? selectedRights.length}</p>
                    </div>
                    <div className="rounded-lg border border-[var(--mopo-border)] p-4">
                      <p className="text-xs text-[var(--mopo-muted)] mb-1">Issues Found</p>
                      <p className="text-lg font-bold text-red-400">{result.issuesFound ?? 3}</p>
                    </div>
                    <div className="rounded-lg border border-[var(--mopo-border)] p-4">
                      <p className="text-xs text-[var(--mopo-muted)] mb-1">Status</p>
                      <Badge variant={result.status === "COMPLETED" ? "success" : "warning"}>{result.status ?? "COMPLETED"}</Badge>
                    </div>
                  </div>

                  {result.analysisResult && (
                    <div className="rounded-lg border border-[var(--mopo-border)] bg-white/2 p-4">
                      <h4 className="text-sm font-semibold text-[var(--mopo-text-primary)] mb-2 flex items-center gap-2">
                        <Info className="h-4 w-4 text-teal-400" /> Key Findings
                      </h4>
                      <p className="text-sm text-[var(--mopo-text-secondary)] leading-relaxed whitespace-pre-wrap">
                        {typeof result.analysisResult === "string"
                          ? result.analysisResult.slice(0, 500)
                          : JSON.stringify(result.analysisResult, null, 2).slice(0, 500)}
                      </p>
                    </div>
                  )}
                </CardContent>
              </Card>
            </div>
          </motion.div>
        )}
      </AnimatePresence>

      {/* History */}
      <motion.div variants={item}>
        <Card>
          <CardHeader>
            <CardTitle className="flex items-center gap-2">
              <Clock className="h-5 w-5 text-[var(--mopo-muted)]" />
              Analysis History
            </CardTitle>
          </CardHeader>
          <CardContent>
            {!history?.data || history.data.length === 0 ? (
              <p className="text-sm text-[var(--mopo-muted)] py-8 text-center">No analyses yet. Run your first rights clearance above.</p>
            ) : (
              <div className="space-y-3">
                {history.data.slice(0, 10).map((h: any) => (
                  <div key={h.id} className="flex items-center gap-4 rounded-lg border border-[var(--mopo-border)]/50 p-4 transition-colors hover:bg-white/5">
                    <Brain className="h-5 w-5 text-teal-400 shrink-0" />
                    <div className="flex-1 min-w-0">
                      <p className="text-sm font-medium text-[var(--mopo-text-primary)] truncate">{h.movieTitle ?? `Movie #${h.movieId}`}</p>
                      <p className="text-xs text-[var(--mopo-muted)]">
                        {h.territoriesAnalyzed ?? 0} territories · {h.rightsTypesChecked ?? 0} rights types
                      </p>
                    </div>
                    <div className="text-right">
                      <div className="text-lg font-bold" style={{
                        color: (h.overallScore ?? 0) >= 80 ? "#10b981" : (h.overallScore ?? 0) >= 60 ? "#f59e0b" : "#ef4444"
                      }}>
                        {h.overallScore ?? "—"}
                      </div>
                      <p className="text-[10px] text-[var(--mopo-muted)]">{h.createdAt ? new Date(h.createdAt).toLocaleDateString() : ""}</p>
                    </div>
                    <RiskBadge level={h.riskLevel ?? "MEDIUM"} />
                  </div>
                ))}
              </div>
            )}
          </CardContent>
        </Card>
      </motion.div>
    </motion.div>
  );
}
