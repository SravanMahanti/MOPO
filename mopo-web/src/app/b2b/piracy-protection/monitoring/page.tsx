'use client';

import { useState } from 'react';
import { useQuery, useMutation } from '@tanstack/react-query';
import { motion } from 'framer-motion';
import {
  Eye,
  Clock,
  AlertTriangle,
  Loader2,
  Bell,
  Search,
  CheckCircle2,
  Settings,
} from 'lucide-react';
import { api } from '@/lib/api';
import type { ApiResponse } from '@/lib/types';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Button } from '@/components/ui/button';
import { Badge } from '@/components/ui/badge';
import { Skeleton } from '@/components/ui/skeleton';
import { FeatureGuide } from '@/components/feature-guide';

const container = {
  hidden: { opacity: 0 },
  show: { opacity: 1, transition: { staggerChildren: 0.06 } },
};

const item = {
  hidden: { opacity: 0, y: 20 },
  show: { opacity: 1, y: 0 },
};

interface MonitoredMovie {
  id: string;
  title: string;
  posterUrl?: string;
  isMonitored: boolean;
  lastScanDate?: string;
  nextScanDate?: string;
  activeThreats: number;
}

interface MonitoringSettings {
  scanFrequency: 'every_6h' | 'every_12h' | 'daily' | 'weekly';
  autoSubmitTakedowns: boolean;
  emailAlerts: boolean;
  inAppAlerts: boolean;
}

export default function MonitoringPage() {
  const [settings, setSettings] = useState<MonitoringSettings>({
    scanFrequency: 'daily',
    autoSubmitTakedowns: false,
    emailAlerts: true,
    inAppAlerts: true,
  });
  const [searchQuery, setSearchQuery] = useState('');

  // Fetch monitored movies
  const { data: moviesData, isLoading: moviesLoading, refetch } = useQuery({
    queryKey: ['monitored-movies'],
    queryFn: async () => {
      try {
        const response = await api.get<ApiResponse<MonitoredMovie[]>>(
          '/api/v1/piracy-protection/monitoring/movies'
        );
        return response.data || [];
      } catch {
        // Return mock data
        return [
          {
            id: '1',
            title: 'The Matrix',
            isMonitored: true,
            lastScanDate: new Date(Date.now() - 2 * 60 * 60 * 1000).toISOString(),
            nextScanDate: new Date(Date.now() + 4 * 60 * 60 * 1000).toISOString(),
            activeThreats: 3,
          },
          {
            id: '2',
            title: 'Inception',
            isMonitored: true,
            lastScanDate: new Date(Date.now() - 8 * 60 * 60 * 1000).toISOString(),
            nextScanDate: new Date(Date.now() + 16 * 60 * 60 * 1000).toISOString(),
            activeThreats: 1,
          },
          {
            id: '3',
            title: 'Interstellar',
            isMonitored: false,
            nextScanDate: new Date(Date.now() + 24 * 60 * 60 * 1000).toISOString(),
            activeThreats: 0,
          },
        ];
      }
    },
  });

  // Toggle monitoring mutation
  const { mutate: toggleMonitoring, isPending: isTogglingMonitoring } = useMutation({
    mutationFn: async ({ movieId, enabled }: { movieId: string; enabled: boolean }) => {
      await api.post(
        `/api/v1/piracy-protection/monitoring/${enabled ? 'enable' : 'disable'}/${movieId}`,
        {}
      );
    },
    onSuccess: () => {
      refetch();
    },
  });

  // Scan mutation
  const { mutate: scanNow, isPending: isScanning } = useMutation({
    mutationFn: async (movieId: string) => {
      await api.post(`/api/v1/piracy-protection/monitoring/scan/${movieId}`, {});
    },
    onSuccess: () => {
      refetch();
    },
  });

  // Save settings mutation
  const { mutate: saveSettings, isPending: isSavingSettings } = useMutation({
    mutationFn: async () => {
      await api.post('/api/v1/piracy-protection/monitoring/settings', settings);
    },
  });

  const movies = moviesData || [];
  const filteredMovies = movies.filter((m) =>
    m.title.toLowerCase().includes(searchQuery.toLowerCase())
  );

  const formatTime = (dateStr?: string) => {
    if (!dateStr) return 'Never';
    const now = new Date();
    const date = new Date(dateStr);
    const diffMs = Math.abs(now.getTime() - date.getTime());
    const diffHours = Math.floor(diffMs / (1000 * 60 * 60));
    const diffDays = Math.floor(diffMs / (1000 * 60 * 60 * 24));

    if (diffHours < 24) {
      return `${diffHours}h ago`;
    }
    return `${diffDays}d ago`;
  };

  const getScanFrequencyLabel = (freq: string) => {
    switch (freq) {
      case 'every_6h':
        return 'Every 6 hours';
      case 'every_12h':
        return 'Every 12 hours';
      case 'daily':
        return 'Daily';
      case 'weekly':
        return 'Weekly';
      default:
        return freq;
    }
  };

  return (
    <div className="min-h-screen bg-gradient-to-br from-[var(--mopo-bg-primary)] to-[var(--mopo-bg-secondary)] p-6">
      <motion.div
        className="max-w-6xl mx-auto"
        variants={container}
        initial="hidden"
        animate="show"
      >
        {/* Feature Guide */}
        <FeatureGuide
          featureId="piracy-monitoring"
          title="Piracy Monitoring"
          description="Configure which films to monitor, set scan frequency, and manage notification preferences."
        />

        {/* Header */}
        <motion.div variants={item} className="mb-8">
          <h1 className="text-3xl font-bold text-[var(--mopo-text-primary)] mb-2">
            Monitoring Settings
          </h1>
          <p className="text-[var(--mopo-text-secondary)]">
            Configure monitoring for your films and notification preferences
          </p>
        </motion.div>

        <div className="grid lg:grid-cols-3 gap-6">
          {/* Monitored Movies */}
          <motion.div variants={item} className="lg:col-span-2">
            <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
              <CardHeader>
                <CardTitle className="flex items-center gap-2">
                  <Eye className="w-5 h-5" />
                  Films Under Monitoring
                </CardTitle>
              </CardHeader>
              <CardContent className="space-y-4">
                {/* Search */}
                <div className="relative">
                  <Search className="absolute left-3 top-1/2 -translate-y-1/2 w-4 h-4 text-[var(--mopo-muted)]" />
                  <input
                    type="text"
                    placeholder="Search films..."
                    value={searchQuery}
                    onChange={(e) => setSearchQuery(e.target.value)}
                    className="w-full pl-10 pr-4 py-2 border border-[var(--mopo-border)] rounded-lg bg-[var(--mopo-input-bg)] text-[var(--mopo-text-primary)] text-sm"
                  />
                </div>

                {/* Films List */}
                {moviesLoading ? (
                  <div className="space-y-3">
                    {Array.from({ length: 3 }).map((_, i) => (
                      <Skeleton key={i} className="h-24 w-full" />
                    ))}
                  </div>
                ) : filteredMovies.length === 0 ? (
                  <div className="text-center py-12">
                    <AlertTriangle className="w-12 h-12 text-[var(--mopo-text-secondary)] mx-auto mb-3 opacity-50" />
                    <p className="text-[var(--mopo-text-secondary)]">
                      {searchQuery ? 'No films found' : 'No films to monitor'}
                    </p>
                  </div>
                ) : (
                  <div className="space-y-3">
                    {filteredMovies.map((movie) => (
                      <div
                        key={movie.id}
                        className="p-4 rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-bg-primary)] hover:border-[var(--mopo-primary)]/30 transition-colors"
                      >
                        <div className="flex items-start justify-between mb-3">
                          <div className="flex-1">
                            <h4 className="font-medium text-[var(--mopo-text-primary)] mb-1">
                              {movie.title}
                            </h4>
                            <div className="flex items-center gap-2 text-xs text-[var(--mopo-text-secondary)]">
                              {movie.isMonitored ? (
                                <>
                                  <CheckCircle2 className="w-3 h-3 text-green-400" />
                                  <span>Monitoring active</span>
                                </>
                              ) : (
                                <>
                                  <AlertTriangle className="w-3 h-3 text-yellow-400" />
                                  <span>Not monitored</span>
                                </>
                              )}
                            </div>
                          </div>
                          <label className="flex items-center gap-2 cursor-pointer">
                            <input
                              type="checkbox"
                              checked={movie.isMonitored}
                              onChange={(e) =>
                                toggleMonitoring({
                                  movieId: movie.id,
                                  enabled: e.target.checked,
                                })
                              }
                              disabled={isTogglingMonitoring}
                              className="rounded"
                            />
                          </label>
                        </div>

                        <div className="grid grid-cols-3 gap-3 mb-3 text-xs">
                          <div>
                            <p className="text-[var(--mopo-text-secondary)] mb-1">
                              Last Scan
                            </p>
                            <p className="text-[var(--mopo-text-primary)] font-medium">
                              {formatTime(movie.lastScanDate)}
                            </p>
                          </div>
                          <div>
                            <p className="text-[var(--mopo-text-secondary)] mb-1">
                              Next Scan
                            </p>
                            <p className="text-[var(--mopo-text-primary)] font-medium">
                              {formatTime(movie.nextScanDate)}
                            </p>
                          </div>
                          <div>
                            <p className="text-[var(--mopo-text-secondary)] mb-1">
                              Active Threats
                            </p>
                            <Badge
                              className={
                                movie.activeThreats > 0
                                  ? 'bg-red-500/20 text-red-400'
                                  : 'bg-green-500/20 text-green-400'
                              }
                            >
                              {movie.activeThreats}
                            </Badge>
                          </div>
                        </div>

                        {movie.isMonitored && (
                          <Button
                            size="sm"
                            variant="secondary"
                            onClick={() => scanNow(movie.id)}
                            disabled={isScanning}
                            className="w-full text-xs"
                          >
                            {isScanning ? (
                              <>
                                <Loader2 className="w-3 h-3 mr-1 animate-spin" />
                                Scanning...
                              </>
                            ) : (
                              <>
                                <Search className="w-3 h-3 mr-1" />
                                Scan Now
                              </>
                            )}
                          </Button>
                        )}
                      </div>
                    ))}
                  </div>
                )}
              </CardContent>
            </Card>
          </motion.div>

          {/* Settings */}
          <motion.div variants={item}>
            <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
              <CardHeader>
                <CardTitle className="flex items-center gap-2">
                  <Settings className="w-5 h-5" />
                  Settings
                </CardTitle>
              </CardHeader>
              <CardContent className="space-y-6">
                {/* Scan Frequency */}
                <div>
                  <label className="block text-sm font-medium text-[var(--mopo-text-primary)] mb-3">
                    Scan Frequency
                  </label>
                  <select
                    value={settings.scanFrequency}
                    onChange={(e) =>
                      setSettings({
                        ...settings,
                        scanFrequency: e.target.value as any,
                      })
                    }
                    className="w-full px-3 py-2 border border-[var(--mopo-border)] rounded-lg bg-[var(--mopo-input-bg)] text-[var(--mopo-text-primary)] text-sm"
                  >
                    <option value="every_6h">Every 6 hours</option>
                    <option value="every_12h">Every 12 hours</option>
                    <option value="daily">Daily</option>
                    <option value="weekly">Weekly</option>
                  </select>
                </div>

                {/* Auto-Submit */}
                <div>
                  <label className="flex items-start gap-3 p-3 rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-bg-primary)] cursor-pointer hover:border-[var(--mopo-primary)]/30 transition-colors">
                    <input
                      type="checkbox"
                      checked={settings.autoSubmitTakedowns}
                      onChange={(e) =>
                        setSettings({
                          ...settings,
                          autoSubmitTakedowns: e.target.checked,
                        })
                      }
                      className="mt-1"
                    />
                    <div>
                      <p className="text-sm font-medium text-[var(--mopo-text-primary)]">
                        Auto-Submit Takedowns
                      </p>
                      <p className="text-xs text-[var(--mopo-text-secondary)] mt-1">
                        Automatically send notices for detected piracy
                      </p>
                    </div>
                  </label>
                  {settings.autoSubmitTakedowns && (
                    <div className="mt-2 p-3 rounded-lg bg-yellow-500/10 border border-yellow-500/20 flex gap-2">
                      <AlertTriangle className="w-4 h-4 text-yellow-400 flex-shrink-0 mt-0.5" />
                      <p className="text-xs text-yellow-200">
                        Notices will be sent automatically without review
                      </p>
                    </div>
                  )}
                </div>

                {/* Notifications */}
                <div className="space-y-3">
                  <p className="text-sm font-medium text-[var(--mopo-text-primary)]">
                    Notifications
                  </p>

                  <label className="flex items-start gap-3 p-3 rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-bg-primary)] cursor-pointer hover:border-[var(--mopo-primary)]/30 transition-colors">
                    <input
                      type="checkbox"
                      checked={settings.emailAlerts}
                      onChange={(e) =>
                        setSettings({
                          ...settings,
                          emailAlerts: e.target.checked,
                        })
                      }
                      className="mt-1"
                    />
                    <div>
                      <p className="text-sm font-medium text-[var(--mopo-text-primary)]">
                        Email Alerts
                      </p>
                      <p className="text-xs text-[var(--mopo-text-secondary)] mt-1">
                        Get notified via email when threats are detected
                      </p>
                    </div>
                  </label>

                  <label className="flex items-start gap-3 p-3 rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-bg-primary)] cursor-pointer hover:border-[var(--mopo-primary)]/30 transition-colors">
                    <input
                      type="checkbox"
                      checked={settings.inAppAlerts}
                      onChange={(e) =>
                        setSettings({
                          ...settings,
                          inAppAlerts: e.target.checked,
                        })
                      }
                      className="mt-1"
                    />
                    <div>
                      <p className="text-sm font-medium text-[var(--mopo-text-primary)]">
                        In-App Alerts
                      </p>
                      <p className="text-xs text-[var(--mopo-text-secondary)] mt-1">
                        See notifications in the dashboard
                      </p>
                    </div>
                  </label>
                </div>

                {/* Save Button */}
                <Button
                  onClick={() => saveSettings()}
                  disabled={isSavingSettings}
                  className="w-full bg-[var(--mopo-primary)] hover:bg-[var(--mopo-primary)]/90 text-white"
                >
                  {isSavingSettings ? (
                    <>
                      <Loader2 className="w-4 h-4 mr-2 animate-spin" />
                      Saving...
                    </>
                  ) : (
                    <>
                      <CheckCircle2 className="w-4 h-4 mr-2" />
                      Save Settings
                    </>
                  )}
                </Button>
              </CardContent>
            </Card>
          </motion.div>
        </div>
      </motion.div>
    </div>
  );
}
