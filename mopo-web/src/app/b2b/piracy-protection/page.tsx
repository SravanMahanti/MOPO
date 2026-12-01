'use client';

import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { motion } from 'framer-motion';
import Link from 'next/link';
import {
  Shield,
  Send,
  AlertCircle,
  CheckCircle2,
  Eye,
  Lock,
  TrendingUp,
  ExternalLink,
  Loader2,
  ChevronRight,
  Sparkles,
  AlertTriangle,
} from 'lucide-react';
import { api } from '@/lib/api';
import type { ApiResponse } from '@/lib/types';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Button } from '@/components/ui/button';
import { Badge } from '@/components/ui/badge';
import { Skeleton } from '@/components/ui/skeleton';
import { StatCard } from '@/components/ui/stat-card';
import { FeatureGuide } from '@/components/feature-guide';

const container = {
  hidden: { opacity: 0 },
  show: { opacity: 1, transition: { staggerChildren: 0.06 } },
};

const item = {
  hidden: { opacity: 0, y: 20 },
  show: { opacity: 1, y: 0 },
};

interface DashboardStats {
  activeThreats: number;
  takedownsSent: number;
  successfulRemovals: number;
  protectionScore: number;
}

interface ActivityItem {
  id: string;
  movieTitle: string;
  url: string;
  timestamp: string;
  status: 'sent' | 'removed' | 'failed' | 'pending';
  action: string;
}

interface MonitoredMovie {
  id: string;
  title: string;
  posterUrl?: string;
  activeThreats: number;
  lastScanDate?: string;
}

export default function PiracyProtectionPage() {
  const [selectedMovie, setSelectedMovie] = useState<string>('');

  // Fetch dashboard stats
  const { data: statsData, isLoading: statsLoading } = useQuery({
    queryKey: ['piracy-protection-stats'],
    queryFn: async () => {
      try {
        const response = await api.get<ApiResponse<DashboardStats>>(
          '/api/v1/piracy-protection/dashboard/stats'
        );
        return response.data;
      } catch {
        // Return mock data for demo
        return {
          activeThreats: 12,
          takedownsSent: 48,
          successfulRemovals: 36,
          protectionScore: 84,
        };
      }
    },
  });

  // Fetch recent activity
  const { data: activityData, isLoading: activityLoading } = useQuery({
    queryKey: ['piracy-protection-activity'],
    queryFn: async () => {
      try {
        const response = await api.get<ApiResponse<ActivityItem[]>>(
          '/api/v1/piracy-protection/dashboard/recent-activity'
        );
        return response.data || [];
      } catch {
        // Return mock data
        return [
          {
            id: '1',
            movieTitle: 'The Matrix',
            url: 'thepiratesbay.org/watch/...',
            timestamp: new Date(Date.now() - 2 * 60 * 60 * 1000).toISOString(),
            status: 'removed' as const,
            action: 'DMCA Removal',
          },
          {
            id: '2',
            movieTitle: 'Inception',
            url: 'streamz.to/movies/...',
            timestamp: new Date(Date.now() - 5 * 60 * 60 * 1000).toISOString(),
            status: 'sent' as const,
            action: 'Notice Sent',
          },
        ];
      }
    },
  });

  // Fetch protected films
  const { data: filmsData, isLoading: filmsLoading } = useQuery({
    queryKey: ['piracy-protection-monitoring'],
    queryFn: async () => {
      try {
        const response = await api.get<ApiResponse<MonitoredMovie[]>>(
          '/api/v1/piracy-protection/monitoring/status'
        );
        return response.data || [];
      } catch {
        // Return mock data
        return [
          { id: '1', title: 'The Matrix', activeThreats: 3, lastScanDate: new Date(Date.now() - 4 * 60 * 60 * 1000).toISOString() },
          { id: '2', title: 'Inception', activeThreats: 1, lastScanDate: new Date(Date.now() - 8 * 60 * 60 * 1000).toISOString() },
          { id: '3', title: 'Interstellar', activeThreats: 5, lastScanDate: new Date(Date.now() - 1 * 24 * 60 * 60 * 1000).toISOString() },
        ];
      }
    },
  });

  const stats = statsData || {
    activeThreats: 0,
    takedownsSent: 0,
    successfulRemovals: 0,
    protectionScore: 0,
  };

  const getStatusColor = (status: string) => {
    switch (status) {
      case 'removed':
        return 'bg-green-500';
      case 'sent':
        return 'bg-blue-500';
      case 'failed':
        return 'bg-red-500';
      case 'pending':
        return 'bg-yellow-500';
      default:
        return 'bg-gray-500';
    }
  };

  const getStatusLabel = (status: string) => {
    switch (status) {
      case 'removed':
        return 'Removed';
      case 'sent':
        return 'Notice Sent';
      case 'failed':
        return 'Failed';
      case 'pending':
        return 'Pending';
      default:
        return status;
    }
  };

  const formatTimeAgo = (timestamp: string) => {
    const now = new Date();
    const date = new Date(timestamp);
    const diffMs = now.getTime() - date.getTime();
    const diffMins = Math.floor(diffMs / (1000 * 60));
    const diffHours = Math.floor(diffMs / (1000 * 60 * 60));
    const diffDays = Math.floor(diffMs / (1000 * 60 * 60 * 24));

    if (diffMins < 60) return `${diffMins}m ago`;
    if (diffHours < 24) return `${diffHours}h ago`;
    return `${diffDays}d ago`;
  };

  return (
    <div className="min-h-screen bg-gradient-to-br from-[var(--mopo-bg-primary)] to-[var(--mopo-bg-secondary)] p-6">
      <motion.div
        className="max-w-7xl mx-auto"
        variants={container}
        initial="hidden"
        animate="show"
      >
        {/* Feature Guide */}
        <FeatureGuide
          featureId="piracy-protection"
          title="Piracy Protection Center"
          description="Detect, monitor, and takedown piracy threats across the web. Set up DMCA authorizations, scan for infringing content, and manage takedown notices all in one place."
        />

        {/* Header */}
        <motion.div variants={item} className="mb-8">
          <div className="flex items-center gap-2 mb-2">
            <Shield className="w-5 h-5 text-red-500" />
            <span className="text-sm font-medium text-[var(--mopo-text-secondary)]">Premium Feature</span>
          </div>
          <h1 className="text-4xl font-bold text-[var(--mopo-text-primary)] mb-2">
            Piracy Protection Center
          </h1>
          <p className="text-[var(--mopo-text-secondary)]">
            Detect, takedown, and monitor piracy threats across the web
          </p>
        </motion.div>

        {/* Stats Cards */}
        <motion.div variants={item} className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4 mb-8">
          {statsLoading ? (
            <>
              {Array.from({ length: 4 }).map((_, i) => (
                <Skeleton key={i} className="h-40 rounded-[var(--radius-lg)]" />
              ))}
            </>
          ) : (
            <>
              <StatCard
                icon={AlertTriangle}
                label="Active Threats"
                value={stats.activeThreats}
                iconColor="#ef4444"
              />
              <StatCard
                icon={Send}
                label="Takedowns Sent"
                value={stats.takedownsSent}
                iconColor="#3b82f6"
              />
              <StatCard
                icon={CheckCircle2}
                label="Successful Removals"
                value={stats.successfulRemovals}
                iconColor="#10b981"
              />
              <StatCard
                icon={Shield}
                label="Protection Score"
                value={`${stats.protectionScore}%`}
                iconColor="#8b5cf6"
              />
            </>
          )}
        </motion.div>

        {/* Action Cards */}
        <motion.div variants={item} className="grid gap-6 lg:grid-cols-3 mb-8">
          {/* Piracy Watch — per-film monitoring (v1) */}
          <Link href="/b2b/piracy-protection/watch">
            <Card className="cursor-pointer hover:border-[var(--mopo-primary)]/40 transition-all duration-200 hover:shadow-lg hover:shadow-[var(--mopo-primary)]/5 h-full">
              <CardHeader>
                <div className="flex items-center justify-between">
                  <CardTitle className="flex items-center gap-2">
                    <Shield className="w-5 h-5 text-amber-400" />
                    Piracy Watch
                  </CardTitle>
                  <ChevronRight className="w-4 h-4 text-[var(--mopo-muted)]" />
                </div>
              </CardHeader>
              <CardContent>
                <p className="text-sm text-[var(--mopo-text-secondary)] mb-4">
                  Register a film to watch for leaks, re-check the web on demand, and review findings.
                </p>
                <Button className="w-full bg-amber-600 hover:bg-amber-500 text-white">
                  Watch a Film
                </Button>
              </CardContent>
            </Card>
          </Link>

          {/* Scan for Piracy */}
          <Link href="/b2b/piracy-protection/scan">
            <Card className="cursor-pointer hover:border-[var(--mopo-primary)]/40 transition-all duration-200 hover:shadow-lg hover:shadow-[var(--mopo-primary)]/5 h-full">
              <CardHeader>
                <div className="flex items-center justify-between">
                  <CardTitle className="flex items-center gap-2">
                    <Eye className="w-5 h-5 text-blue-400" />
                    Scan for Piracy
                  </CardTitle>
                  <ChevronRight className="w-4 h-4 text-[var(--mopo-muted)]" />
                </div>
              </CardHeader>
              <CardContent>
                <p className="text-sm text-[var(--mopo-text-secondary)] mb-4">
                  Search the web for unauthorized copies of your films and generate DMCA notices.
                </p>
                <Button className="w-full bg-blue-600 hover:bg-blue-500 text-white">
                  Start Scan
                </Button>
              </CardContent>
            </Card>
          </Link>

          {/* Manage Takedowns */}
          <Link href="/b2b/piracy-protection/takedowns">
            <Card className="cursor-pointer hover:border-[var(--mopo-primary)]/40 transition-all duration-200 hover:shadow-lg hover:shadow-[var(--mopo-primary)]/5 h-full">
              <CardHeader>
                <div className="flex items-center justify-between">
                  <CardTitle className="flex items-center gap-2">
                    <Send className="w-5 h-5 text-green-400" />
                    Manage Takedowns
                  </CardTitle>
                  <ChevronRight className="w-4 h-4 text-[var(--mopo-muted)]" />
                </div>
              </CardHeader>
              <CardContent>
                <p className="text-sm text-[var(--mopo-text-secondary)] mb-4">
                  Track all sent notices and monitor removal status across platforms.
                </p>
                <Badge className="bg-blue-500/20 text-blue-400 border-blue-500/30 mb-3">
                  {stats.takedownsSent} Pending
                </Badge>
                <Button variant="secondary" className="w-full">
                  View Dashboard
                </Button>
              </CardContent>
            </Card>
          </Link>

          {/* Authorization Setup */}
          <Link href="/b2b/piracy-protection/authorize">
            <Card className="cursor-pointer hover:border-[var(--mopo-primary)]/40 transition-all duration-200 hover:shadow-lg hover:shadow-[var(--mopo-primary)]/5 h-full">
              <CardHeader>
                <div className="flex items-center justify-between">
                  <CardTitle className="flex items-center gap-2">
                    <Lock className="w-5 h-5 text-purple-400" />
                    Authorization Setup
                  </CardTitle>
                  <ChevronRight className="w-4 h-4 text-[var(--mopo-muted)]" />
                </div>
              </CardHeader>
              <CardContent>
                <p className="text-sm text-[var(--mopo-text-secondary)] mb-4">
                  Authorize MOPO to send DMCA notices on your behalf.
                </p>
                <Badge className="bg-green-500/20 text-green-400 border-green-500/30 mb-3">
                  Authorized
                </Badge>
                <Button variant="secondary" className="w-full">
                  Manage Auth
                </Button>
              </CardContent>
            </Card>
          </Link>
        </motion.div>

        {/* Recent Activity */}
        <motion.div variants={item}>
          <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
            <CardHeader>
              <CardTitle className="flex items-center gap-2">
                <TrendingUp className="w-5 h-5" />
                Recent Activity
              </CardTitle>
            </CardHeader>
            <CardContent>
              {activityLoading ? (
                <div className="space-y-3">
                  {Array.from({ length: 5 }).map((_, i) => (
                    <Skeleton key={i} className="h-12 w-full" />
                  ))}
                </div>
              ) : (
                <>
                  {(!activityData || activityData.length === 0) ? (
                    <div className="text-center py-12">
                      <AlertCircle className="w-12 h-12 text-[var(--mopo-text-secondary)] mx-auto mb-3 opacity-50" />
                      <p className="text-[var(--mopo-text-secondary)]">No recent activity</p>
                    </div>
                  ) : (
                    <div className="space-y-3">
                      {activityData.slice(0, 10).map((activity) => (
                        <div
                          key={activity.id}
                          className="flex items-center gap-4 p-4 rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-bg-primary)] hover:border-[var(--mopo-primary)]/30 transition-colors"
                        >
                          <div className={`h-3 w-3 rounded-full ${getStatusColor(activity.status)}`} />
                          <div className="flex-1 min-w-0">
                            <p className="text-sm font-medium text-[var(--mopo-text-primary)]">
                              {activity.movieTitle}
                            </p>
                            <p className="text-xs text-[var(--mopo-text-secondary)] truncate">
                              {activity.url}
                            </p>
                          </div>
                          <div className="text-right">
                            <Badge
                              variant={
                                activity.status === 'removed'
                                  ? 'success'
                                  : activity.status === 'sent'
                                    ? 'secondary'
                                    : activity.status === 'failed'
                                      ? 'danger'
                                      : 'warning'
                              }
                            >
                              {getStatusLabel(activity.status)}
                            </Badge>
                            <p className="text-xs text-[var(--mopo-text-secondary)] mt-1">
                              {formatTimeAgo(activity.timestamp)}
                            </p>
                          </div>
                        </div>
                      ))}
                    </div>
                  )}
                </>
              )}
            </CardContent>
          </Card>
        </motion.div>

        {/* Protected Films */}
        <motion.div variants={item} className="mt-8">
          <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
            <CardHeader>
              <div className="flex items-center justify-between">
                <CardTitle className="flex items-center gap-2">
                  <Sparkles className="w-5 h-5" />
                  Films Under Active Monitoring
                </CardTitle>
                <Link href="/b2b/piracy-protection/monitoring">
                  <Button variant="ghost" size="sm">
                    View All <ChevronRight className="w-3 h-3 ml-1" />
                  </Button>
                </Link>
              </div>
            </CardHeader>
            <CardContent>
              {filmsLoading ? (
                <div className="flex gap-4 overflow-x-auto pb-2">
                  {Array.from({ length: 3 }).map((_, i) => (
                    <Skeleton key={i} className="h-32 w-40 flex-shrink-0 rounded-lg" />
                  ))}
                </div>
              ) : (
                <>
                  {(!filmsData || filmsData.length === 0) ? (
                    <div className="text-center py-12">
                      <Shield className="w-12 h-12 text-[var(--mopo-text-secondary)] mx-auto mb-3 opacity-50" />
                      <p className="text-[var(--mopo-text-secondary)]">No films under monitoring</p>
                    </div>
                  ) : (
                    <div className="flex gap-4 overflow-x-auto pb-2">
                      {filmsData.map((film) => (
                        <div
                          key={film.id}
                          className="flex-shrink-0 w-40 p-4 rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-bg-primary)] hover:border-[var(--mopo-primary)]/30 transition-colors"
                        >
                          {film.posterUrl && (
                            <img
                              src={film.posterUrl}
                              alt={film.title}
                              className="w-full h-24 object-cover rounded mb-3"
                            />
                          )}
                          <h4 className="text-sm font-medium text-[var(--mopo-text-primary)] truncate">
                            {film.title}
                          </h4>
                          <div className="mt-2 space-y-2">
                            <div className="flex items-center justify-between text-xs">
                              <span className="text-[var(--mopo-text-secondary)]">Active Threats:</span>
                              <Badge
                                className={
                                  film.activeThreats > 3
                                    ? 'bg-red-500/20 text-red-400'
                                    : film.activeThreats > 0
                                      ? 'bg-yellow-500/20 text-yellow-400'
                                      : 'bg-green-500/20 text-green-400'
                                }
                              >
                                {film.activeThreats}
                              </Badge>
                            </div>
                            {film.lastScanDate && (
                              <p className="text-xs text-[var(--mopo-text-secondary)]">
                                Last scan: {formatTimeAgo(film.lastScanDate)}
                              </p>
                            )}
                          </div>
                        </div>
                      ))}
                    </div>
                  )}
                </>
              )}
            </CardContent>
          </Card>
        </motion.div>
      </motion.div>
    </div>
  );
}
