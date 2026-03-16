"use client";

import { useState } from "react";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { motion } from "framer-motion";
import {
  Shield, AlertTriangle, Search, Download, RefreshCw,
  Globe, ExternalLink, Eye, Activity,
} from "lucide-react";
import { api } from "@/lib/api";
import type { ApiResponse } from "@/lib/types";
import { StatCard } from "@/components/ui/stat-card";
import { Card, CardHeader, CardTitle, CardContent } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Skeleton } from "@/components/ui/skeleton";
import { DataTable } from "@/components/ui/data-table";

const container = { hidden: { opacity: 0 }, show: { opacity: 1, transition: { staggerChildren: 0.06 } } };
const item = { hidden: { opacity: 0, y: 20 }, show: { opacity: 1, y: 0 } };

function severityBadge(severity: string) {
  const variant = severity === "HIGH" ? "danger" : severity === "MEDIUM" ? "warning" : "secondary";
  return <Badge variant={variant}>{severity}</Badge>;
}

export default function PiracyPage() {
  const [movieId, setMovieId] = useState("1");
  const queryClient = useQueryClient();

  const { data: moviesData } = useQuery({
    queryKey: ["movie-list"],
    queryFn: () => api.get<ApiResponse<any[]>>("/api/v1/analytics/movies/search", { params: { query: "" } }),
  });

  const { data, isLoading } = useQuery({
    queryKey: ["piracy", movieId],
    queryFn: () => api.get<ApiResponse<any>>(`/api/v1/analytics/piracy/${movieId}`),
    enabled: !!movieId,
  });

  const scanMutation = useMutation({
    mutationFn: () => api.post<ApiResponse<any>>(`/api/v1/analytics/piracy/${movieId}/scan`),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["piracy", movieId] }),
  });

  const piracy = data?.data;
  const movies = moviesData?.data ?? [];
  const reports = piracy?.reports ?? [];

  const reportColumns = [
    { key: "website", header: "Website", render: (r: any) => (
      <div className="flex items-center gap-2">
        <Globe className="h-4 w-4 text-[var(--mopo-muted)]" />
        <span className="truncate max-w-[200px]">{r.website ?? r.source}</span>
        {r.url && (
          <a href={r.url} target="_blank" rel="noopener noreferrer" className="text-[var(--mopo-primary)] hover:text-[var(--mopo-btn-hover)]">
            <ExternalLink className="h-3 w-3" />
          </a>
        )}
      </div>
    )},
    { key: "type", header: "Type" },
    { key: "severity", header: "Severity", render: (r: any) => severityBadge(r.severity ?? "LOW") },
    { key: "confidence", header: "Confidence", render: (r: any) => (
      <div className="flex items-center gap-2">
        <div className="h-2 flex-1 max-w-[100px] rounded-full bg-[var(--mopo-input-bg)]">
          <div
            className="h-full rounded-full bg-[var(--mopo-primary)]"
            style={{ width: `${r.confidence ?? 0}%` }}
          />
        </div>
        <span className="text-xs text-[var(--mopo-muted)]">{r.confidence ?? 0}%</span>
      </div>
    )},
    { key: "detectedAt", header: "Detected" },
  ];

  return (
    <motion.div variants={container} initial="hidden" animate="show" className="space-y-8">
      <motion.div variants={item} className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-3xl font-extrabold tracking-tight">
            <Shield className="mr-2 inline h-8 w-8 text-red-400" />
            Piracy Detection
          </h1>
          <p className="mt-1 text-[var(--mopo-text-secondary)]">AI-powered monitoring for unauthorized content distribution.</p>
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
          <Button onClick={() => scanMutation.mutate()} loading={scanMutation.isPending}>
            <RefreshCw className="h-4 w-4" />
            Scan Now
          </Button>
        </div>
      </motion.div>

      {/* Stats */}
      {isLoading ? (
        <div className="grid gap-4 sm:grid-cols-3">
          {Array.from({ length: 3 }).map((_, i) => <Skeleton key={i} className="h-36 rounded-[var(--radius-lg)]" />)}
        </div>
      ) : (
        <motion.div variants={item} className="grid gap-4 sm:grid-cols-3">
          <StatCard icon={AlertTriangle} label="Total Reports" value={piracy?.totalReports ?? reports.length} iconColor="#ef4444" />
          <StatCard icon={Activity} label="Active Threats" value={piracy?.activeThreats ?? 0} iconColor="#f59e0b" />
          <StatCard
            icon={Shield}
            label="Risk Level"
            value={piracy?.riskLevel ?? "LOW"}
            iconColor={piracy?.riskLevel === "HIGH" ? "#ef4444" : piracy?.riskLevel === "MEDIUM" ? "#f59e0b" : "#10b981"}
          />
        </motion.div>
      )}

      {/* Alert Cards */}
      {!isLoading && reports.filter((r: any) => r.severity === "HIGH").length > 0 && (
        <motion.div variants={item}>
          <h2 className="mb-3 text-lg font-bold text-red-400 flex items-center gap-2">
            <AlertTriangle className="h-5 w-5" />
            High Severity Alerts
          </h2>
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {reports.filter((r: any) => r.severity === "HIGH").map((r: any, i: number) => (
              <Card key={i} className="border-red-500/30 bg-red-500/5 p-4">
                <div className="flex items-start gap-3">
                  <AlertTriangle className="h-5 w-5 shrink-0 text-red-400 mt-0.5" />
                  <div className="min-w-0 flex-1">
                    <p className="text-sm font-semibold text-[var(--mopo-text-primary)] truncate">{r.website ?? r.source}</p>
                    <p className="text-xs text-[var(--mopo-muted)] mt-1">{r.type} &middot; {r.confidence}% confidence</p>
                  </div>
                  {severityBadge("HIGH")}
                </div>
              </Card>
            ))}
          </div>
        </motion.div>
      )}

      {/* Report Table */}
      <motion.div variants={item}>
        <Card>
          <CardHeader className="flex-row items-center justify-between">
            <CardTitle className="flex items-center gap-2">
              <Eye className="h-5 w-5 text-[var(--mopo-primary)]" />
              All Reports
            </CardTitle>
            <Button variant="outline" size="sm">
              <Download className="h-4 w-4" />
              Export
            </Button>
          </CardHeader>
          <CardContent>
            {isLoading ? (
              <Skeleton className="h-48" />
            ) : reports.length > 0 ? (
              <DataTable columns={reportColumns} data={reports} />
            ) : (
              <p className="py-8 text-center text-sm text-[var(--mopo-muted)]">No piracy reports found. Run a scan to detect threats.</p>
            )}
          </CardContent>
        </Card>
      </motion.div>
    </motion.div>
  );
}
