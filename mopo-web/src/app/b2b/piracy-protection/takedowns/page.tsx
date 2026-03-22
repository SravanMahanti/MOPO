'use client';

import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { motion } from 'framer-motion';
import {
  Send,
  Clock,
  CheckCircle2,
  XCircle,
  AlertTriangle,
  Filter,
  Eye,
  RotateCcw,
  Loader2,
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

interface TakedownRecord {
  id: string;
  movieTitle: string;
  url: string;
  platform: string;
  noticeType: 'DMCA' | 'DSA' | 'OSA' | 'Google';
  status: 'pending' | 'sent' | 'removed' | 'failed';
  sentDate: string;
  removedDate?: string;
  noticeId?: string;
}

interface SummaryStats {
  totalSent: number;
  pendingResponse: number;
  successfulRemovals: number;
  averageRemovalTime: number;
}

export default function TakedownsPage() {
  const [activeTab, setActiveTab] = useState<'all' | 'pending' | 'sent' | 'removed' | 'failed'>('all');
  const [movieFilter, setMovieFilter] = useState<string>('');
  const [dateRange, setDateRange] = useState<{ from: string; to: string }>({
    from: '',
    to: '',
  });

  // Fetch takedown records
  const { data: recordsData, isLoading: recordsLoading } = useQuery({
    queryKey: ['piracy-takedowns', activeTab, movieFilter, dateRange],
    queryFn: async () => {
      try {
        const response = await api.get<ApiResponse<TakedownRecord[]>>(
          '/api/v1/piracy-protection/takedowns',
          {
            params: {
              status: activeTab === 'all' ? undefined : activeTab,
              movieId: movieFilter || undefined,
              fromDate: dateRange.from || undefined,
              toDate: dateRange.to || undefined,
            },
          }
        );
        return response.data || [];
      } catch {
        // Return mock data for demo
        return [
          {
            id: '1',
            movieTitle: 'The Matrix',
            url: 'thepiratebay.org/watch/matrix',
            platform: 'The Pirate Bay',
            noticeType: 'DMCA',
            status: 'removed',
            sentDate: new Date(Date.now() - 7 * 24 * 60 * 60 * 1000).toISOString(),
            removedDate: new Date(Date.now() - 5 * 24 * 60 * 60 * 1000).toISOString(),
          },
          {
            id: '2',
            movieTitle: 'Inception',
            url: 'streamz.to/movies/inception',
            platform: 'Streamz',
            noticeType: 'DMCA',
            status: 'sent',
            sentDate: new Date(Date.now() - 2 * 24 * 60 * 60 * 1000).toISOString(),
          },
          {
            id: '3',
            movieTitle: 'Interstellar',
            url: 'movies.example.com/pirated',
            platform: 'Movies Example',
            noticeType: 'Google',
            status: 'pending',
            sentDate: new Date(Date.now() - 1 * 60 * 60 * 1000).toISOString(),
          },
        ];
      }
    },
  });

  // Fetch summary stats
  const { data: summaryData, isLoading: summaryLoading } = useQuery({
    queryKey: ['piracy-takedowns-summary'],
    queryFn: async () => {
      try {
        const response = await api.get<ApiResponse<SummaryStats>>(
          '/api/v1/piracy-protection/takedowns/summary'
        );
        return response.data;
      } catch {
        // Return mock data
        return {
          totalSent: 48,
          pendingResponse: 5,
          successfulRemovals: 36,
          averageRemovalTime: 3,
        };
      }
    },
  });

  const records = recordsData || [];
  const stats = summaryData;

  const getStatusIcon = (status: string) => {
    switch (status) {
      case 'removed':
        return <CheckCircle2 className="w-5 h-5 text-green-400" />;
      case 'sent':
        return <Clock className="w-5 h-5 text-yellow-400" />;
      case 'pending':
        return <AlertTriangle className="w-5 h-5 text-blue-400" />;
      case 'failed':
        return <XCircle className="w-5 h-5 text-red-400" />;
      default:
        return null;
    }
  };

  const getStatusBadgeVariant = (status: string) => {
    switch (status) {
      case 'removed':
        return 'success';
      case 'sent':
        return 'warning';
      case 'pending':
        return 'secondary';
      case 'failed':
        return 'danger';
      default:
        return 'secondary';
    }
  };

  const getStatusLabel = (status: string) => {
    return status.charAt(0).toUpperCase() + status.slice(1).replace('_', ' ');
  };

  const filteredRecords = records.filter((record) => {
    if (activeTab !== 'all' && record.status !== activeTab) return false;
    if (movieFilter && record.movieTitle !== movieFilter) return false;
    return true;
  });

  const formatDate = (dateStr: string) => {
    return new Date(dateStr).toLocaleDateString('en-US', {
      month: 'short',
      day: 'numeric',
      year: 'numeric',
      hour: '2-digit',
      minute: '2-digit',
    });
  };

  const tabs = [
    { id: 'all' as const, label: 'All', count: records.length },
    {
      id: 'pending' as const,
      label: 'Pending',
      count: records.filter((r) => r.status === 'pending').length,
    },
    {
      id: 'sent' as const,
      label: 'Sent',
      count: records.filter((r) => r.status === 'sent').length,
    },
    {
      id: 'removed' as const,
      label: 'Removed',
      count: records.filter((r) => r.status === 'removed').length,
    },
    {
      id: 'failed' as const,
      label: 'Failed',
      count: records.filter((r) => r.status === 'failed').length,
    },
  ];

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
          featureId="piracy-takedowns"
          title="Takedown Dashboard"
          description="Track all DMCA and DSA notices you've sent. Monitor removal status, view detailed records, and follow up on failed takedowns."
        />

        {/* Header */}
        <motion.div variants={item} className="mb-8">
          <h1 className="text-3xl font-bold text-[var(--mopo-text-primary)] mb-2">
            Takedown History
          </h1>
          <p className="text-[var(--mopo-text-secondary)]">
            Track and manage all takedown notices
          </p>
        </motion.div>

        {/* Summary Stats */}
        <motion.div variants={item} className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4 mb-8">
          {summaryLoading ? (
            <>
              {Array.from({ length: 4 }).map((_, i) => (
                <Skeleton key={i} className="h-40 rounded-[var(--radius-lg)]" />
              ))}
            </>
          ) : stats ? (
            <>
              <StatCard
                icon={Send}
                label="Total Sent"
                value={stats.totalSent}
                iconColor="#3b82f6"
              />
              <StatCard
                icon={Clock}
                label="Pending Response"
                value={stats.pendingResponse}
                iconColor="#f59e0b"
              />
              <StatCard
                icon={CheckCircle2}
                label="Successful Removals"
                value={stats.successfulRemovals}
                iconColor="#10b981"
              />
              <StatCard
                icon={AlertTriangle}
                label="Avg Removal Time"
                value={`${stats.averageRemovalTime}d`}
                iconColor="#8b5cf6"
              />
            </>
          ) : null}
        </motion.div>

        {/* Filters & Tabs */}
        <motion.div variants={item} className="mb-6">
          <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
            <CardContent className="pt-6">
              <div className="flex flex-col lg:flex-row gap-4 items-start lg:items-center justify-between mb-6">
                {/* Tabs */}
                <div className="flex gap-2 overflow-x-auto pb-2">
                  {tabs.map((tab) => (
                    <button
                      key={tab.id}
                      onClick={() => setActiveTab(tab.id)}
                      className={`px-4 py-2 rounded-lg font-medium text-sm transition-all whitespace-nowrap ${
                        activeTab === tab.id
                          ? 'bg-[var(--mopo-primary)] text-white'
                          : 'bg-[var(--mopo-bg-primary)] text-[var(--mopo-text-secondary)] hover:text-[var(--mopo-text-primary)]'
                      }`}
                    >
                      {tab.label}
                      <span className="ml-2 text-xs opacity-70">({tab.count})</span>
                    </button>
                  ))}
                </div>

                {/* Filter Button */}
                <Button
                  variant="secondary"
                  size="sm"
                  className="gap-2"
                >
                  <Filter className="w-4 h-4" />
                  Filters
                </Button>
              </div>

              {/* Filter Controls */}
              <div className="flex flex-col lg:flex-row gap-3">
                <div className="flex-1">
                  <label className="block text-xs font-medium text-[var(--mopo-text-secondary)] mb-2">
                    Movie
                  </label>
                  <input
                    type="text"
                    placeholder="Filter by movie title"
                    value={movieFilter}
                    onChange={(e) => setMovieFilter(e.target.value)}
                    className="w-full px-3 py-2 border border-[var(--mopo-border)] rounded-lg bg-[var(--mopo-input-bg)] text-[var(--mopo-text-primary)] text-sm"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-[var(--mopo-text-secondary)] mb-2">
                    From Date
                  </label>
                  <input
                    type="date"
                    value={dateRange.from}
                    onChange={(e) =>
                      setDateRange({ ...dateRange, from: e.target.value })
                    }
                    className="w-full px-3 py-2 border border-[var(--mopo-border)] rounded-lg bg-[var(--mopo-input-bg)] text-[var(--mopo-text-primary)] text-sm"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-[var(--mopo-text-secondary)] mb-2">
                    To Date
                  </label>
                  <input
                    type="date"
                    value={dateRange.to}
                    onChange={(e) =>
                      setDateRange({ ...dateRange, to: e.target.value })
                    }
                    className="w-full px-3 py-2 border border-[var(--mopo-border)] rounded-lg bg-[var(--mopo-input-bg)] text-[var(--mopo-text-primary)] text-sm"
                  />
                </div>
              </div>
            </CardContent>
          </Card>
        </motion.div>

        {/* Records Table */}
        <motion.div variants={item}>
          <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
            <CardContent className="pt-6">
              {recordsLoading ? (
                <div className="space-y-3">
                  {Array.from({ length: 5 }).map((_, i) => (
                    <Skeleton key={i} className="h-16 w-full" />
                  ))}
                </div>
              ) : filteredRecords.length === 0 ? (
                <div className="text-center py-12">
                  <AlertTriangle className="w-12 h-12 text-[var(--mopo-text-secondary)] mx-auto mb-3 opacity-50" />
                  <p className="text-[var(--mopo-text-secondary)]">
                    No takedown records found
                  </p>
                </div>
              ) : (
                <div className="overflow-x-auto">
                  <table className="w-full text-sm">
                    <thead>
                      <tr className="border-b border-[var(--mopo-border)]">
                        <th className="text-left py-3 px-4 font-medium text-[var(--mopo-text-secondary)]">
                          Movie
                        </th>
                        <th className="text-left py-3 px-4 font-medium text-[var(--mopo-text-secondary)]">
                          URL
                        </th>
                        <th className="text-left py-3 px-4 font-medium text-[var(--mopo-text-secondary)]">
                          Platform
                        </th>
                        <th className="text-left py-3 px-4 font-medium text-[var(--mopo-text-secondary)]">
                          Type
                        </th>
                        <th className="text-left py-3 px-4 font-medium text-[var(--mopo-text-secondary)]">
                          Status
                        </th>
                        <th className="text-left py-3 px-4 font-medium text-[var(--mopo-text-secondary)]">
                          Sent Date
                        </th>
                        <th className="text-right py-3 px-4 font-medium text-[var(--mopo-text-secondary)]">
                          Actions
                        </th>
                      </tr>
                    </thead>
                    <tbody>
                      {filteredRecords.map((record) => (
                        <tr
                          key={record.id}
                          className="border-b border-[var(--mopo-border)] hover:bg-white/5 transition-colors"
                        >
                          <td className="py-3 px-4">
                            <span className="font-medium text-[var(--mopo-text-primary)]">
                              {record.movieTitle}
                            </span>
                          </td>
                          <td className="py-3 px-4">
                            <code className="text-xs text-[var(--mopo-text-secondary)] truncate max-w-xs block">
                              {record.url}
                            </code>
                          </td>
                          <td className="py-3 px-4">
                            <span className="text-[var(--mopo-text-secondary)]">
                              {record.platform}
                            </span>
                          </td>
                          <td className="py-3 px-4">
                            <Badge variant="secondary" className="text-xs">
                              {record.noticeType}
                            </Badge>
                          </td>
                          <td className="py-3 px-4">
                            <div className="flex items-center gap-2">
                              {getStatusIcon(record.status)}
                              <Badge variant={getStatusBadgeVariant(record.status)}>
                                {getStatusLabel(record.status)}
                              </Badge>
                            </div>
                          </td>
                          <td className="py-3 px-4">
                            <span className="text-xs text-[var(--mopo-text-secondary)]">
                              {formatDate(record.sentDate)}
                            </span>
                          </td>
                          <td className="py-3 px-4 text-right">
                            <div className="flex justify-end gap-2">
                              <Button
                                variant="ghost"
                                size="sm"
                                className="h-8 w-8 p-0"
                                title="View notice"
                              >
                                <Eye className="w-4 h-4" />
                              </Button>
                              {record.status === 'failed' && (
                                <Button
                                  variant="ghost"
                                  size="sm"
                                  className="h-8 w-8 p-0 text-yellow-400 hover:text-yellow-300 hover:bg-yellow-500/10"
                                  title="Retry"
                                >
                                  <RotateCcw className="w-4 h-4" />
                                </Button>
                              )}
                            </div>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </CardContent>
          </Card>
        </motion.div>
      </motion.div>
    </div>
  );
}
