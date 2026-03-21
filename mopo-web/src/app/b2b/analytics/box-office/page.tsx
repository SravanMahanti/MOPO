"use client";

import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { motion } from "framer-motion";
import {
  TrendingUp, DollarSign, Ticket, BarChart3,
  Film, Calendar, Users,
} from "lucide-react";
import { AreaChart, Area, BarChart, Bar, XAxis, YAxis, CartesianGrid, Tooltip, ResponsiveContainer, Legend } from "recharts";
import { api } from "@/lib/api";
import type { ApiResponse } from "@/lib/types";
import { StatCard } from "@/components/ui/stat-card";
import { Card, CardHeader, CardTitle, CardContent } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { Skeleton } from "@/components/ui/skeleton";
import { DataTable } from "@/components/ui/data-table";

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

export default function BoxOfficePage() {
  const [movieId, setMovieId] = useState("1");

  const { data: moviesData } = useQuery({
    queryKey: ["movie-list"],
    queryFn: () => api.get<ApiResponse<any[]>>("/api/v1/analytics/movies/search", { params: { query: "" } }),
  });

  const { data, isLoading } = useQuery({
    queryKey: ["box-office", movieId],
    queryFn: () => api.get<ApiResponse<any>>(`/api/v1/analytics/box-office/${movieId}`),
    enabled: !!movieId,
  });

  const bo = data?.data;
  const movies = moviesData?.data ?? [];

  const revenueData = bo?.revenueOverTime ?? [];
  const ticketBreakdown = bo?.ticketBreakdown ?? [
    { type: "Regular", count: bo?.regularTickets ?? 0 },
    { type: "Premium", count: bo?.premiumTickets ?? 0 },
    { type: "VIP", count: bo?.vipTickets ?? 0 },
  ];

  const salesColumns = [
    { key: "date", header: "Date" },
    { key: "theater", header: "Theater" },
    { key: "tickets", header: "Tickets" },
    { key: "revenue", header: "Revenue", render: (r: any) => `$${(r.revenue ?? 0).toLocaleString()}` },
    { key: "occupancy", header: "Occupancy", render: (r: any) => `${r.occupancy ?? 0}%` },
  ];

  return (
    <motion.div variants={container} initial="hidden" animate="show" className="space-y-8">
      <motion.div variants={item} className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-3xl font-extrabold tracking-tight">
            <TrendingUp className="mr-2 inline h-8 w-8 text-emerald-400" />
            Box Office Analytics
          </h1>
          <p className="mt-1 text-[var(--mopo-text-secondary)]">Revenue, tickets, and occupancy insights.</p>
        </div>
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
      </motion.div>

      {/* KPI Cards */}
      {isLoading ? (
        <div className="grid gap-4 sm:grid-cols-3">
          {Array.from({ length: 3 }).map((_, i) => <Skeleton key={i} className="h-36 rounded-[var(--radius-lg)]" />)}
        </div>
      ) : movieId ? (
        <motion.div variants={item} className="grid gap-4 sm:grid-cols-3">
          <StatCard
            icon={DollarSign}
            label="Total Gross"
            value={`$${(bo?.totalGross ?? 0).toLocaleString()}`}
            iconColor="#10b981"
          />
          <StatCard
            icon={Ticket}
            label="Total Tickets"
            value={(bo?.totalTickets ?? 0).toLocaleString()}
            iconColor="#3b82f6"
          />
          <StatCard
            icon={Users}
            label="Avg Occupancy"
            value={`${bo?.avgOccupancy ?? 0}%`}
            iconColor="var(--mopo-accent)"
          />
        </motion.div>
      ) : (
        <motion.div variants={item}>
          <Card className="border-[var(--mopo-border)]/50">
            <CardContent className="pt-12 pb-12 text-center">
              <Film className="h-12 w-12 mx-auto mb-4 text-[var(--mopo-muted)] opacity-30" />
              <p className="text-sm text-[var(--mopo-muted)]">Select a movie to view box office analytics</p>
            </CardContent>
          </Card>
        </motion.div>
      )}

      {/* Charts Row */}
      {movieId && (
        <div className="grid gap-6 lg:grid-cols-2">
          <motion.div variants={item}>
            <Card>
              <CardHeader>
                <CardTitle className="flex items-center gap-2">
                  <TrendingUp className="h-5 w-5 text-[var(--mopo-primary)]" />
                  Revenue Over Time
                </CardTitle>
              </CardHeader>
              <CardContent>
                {isLoading ? (
                  <Skeleton className="h-64" />
                ) : revenueData.length > 0 ? (
                  <ResponsiveContainer width="100%" height={280}>
                    <AreaChart data={revenueData}>
                      <defs>
                        <linearGradient id="revGrad" x1="0" y1="0" x2="0" y2="1">
                          <stop offset="5%" stopColor="var(--mopo-primary)" stopOpacity={0.3} />
                          <stop offset="95%" stopColor="var(--mopo-primary)" stopOpacity={0} />
                        </linearGradient>
                      </defs>
                      <CartesianGrid strokeDasharray="3 3" stroke="var(--mopo-border)" />
                      <XAxis dataKey="date" stroke="var(--mopo-muted)" fontSize={12} />
                      <YAxis stroke="var(--mopo-muted)" fontSize={12} tickFormatter={(v) => `$${(v / 1000).toFixed(0)}k`} />
                      <Tooltip {...chartTooltipStyle} />
                      <Area type="monotone" dataKey="revenue" stroke="var(--mopo-primary)" fill="url(#revGrad)" strokeWidth={2} />
                    </AreaChart>
                  </ResponsiveContainer>
                ) : (
                  <div className="h-64 flex items-center justify-center">
                    <p className="text-sm text-[var(--mopo-muted)]">No data available</p>
                  </div>
                )}
              </CardContent>
            </Card>
          </motion.div>

          <motion.div variants={item}>
            <Card>
              <CardHeader>
                <CardTitle className="flex items-center gap-2">
                  <BarChart3 className="h-5 w-5 text-[var(--mopo-accent)]" />
                  Ticket Breakdown
                </CardTitle>
              </CardHeader>
              <CardContent>
                {isLoading ? (
                  <Skeleton className="h-64" />
                ) : ticketBreakdown.length > 0 ? (
                  <ResponsiveContainer width="100%" height={280}>
                    <BarChart data={ticketBreakdown}>
                      <CartesianGrid strokeDasharray="3 3" stroke="var(--mopo-border)" />
                      <XAxis dataKey="type" stroke="var(--mopo-muted)" fontSize={12} />
                      <YAxis stroke="var(--mopo-muted)" fontSize={12} />
                      <Tooltip {...chartTooltipStyle} />
                      <Legend />
                      <Bar dataKey="count" name="Tickets" fill="var(--mopo-primary)" radius={[6, 6, 0, 0]} />
                    </BarChart>
                  </ResponsiveContainer>
                ) : (
                  <div className="h-64 flex items-center justify-center">
                    <p className="text-sm text-[var(--mopo-muted)]">No data available</p>
                  </div>
                )}
              </CardContent>
            </Card>
          </motion.div>
        </div>
      )}

      {/* Sales Table */}
      {movieId && (
        <motion.div variants={item}>
          <Card>
            <CardHeader>
              <CardTitle className="flex items-center gap-2">
                <Ticket className="h-5 w-5 text-[var(--mopo-primary)]" />
                Sales Data
              </CardTitle>
            </CardHeader>
            <CardContent>
              {isLoading ? (
                <Skeleton className="h-48" />
              ) : (bo?.salesData ?? []).length > 0 ? (
                <DataTable columns={salesColumns} data={bo.salesData} />
              ) : (
                <div className="py-8 text-center">
                  <Ticket className="h-10 w-10 mx-auto mb-2 text-[var(--mopo-muted)] opacity-30" />
                  <p className="text-sm text-[var(--mopo-muted)]">No sales data available yet.</p>
                </div>
              )}
            </CardContent>
          </Card>
        </motion.div>
      )}
    </motion.div>
  );
}
