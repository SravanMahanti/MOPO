'use client';

import { useState } from 'react';
import { useQuery, useMutation } from '@tanstack/react-query';
import { motion } from 'framer-motion';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Badge } from '@/components/ui/badge';
import { Skeleton } from '@/components/ui/skeleton';
import { StatCard } from '@/components/ui/stat-card';
import { FeatureGuide } from '@/components/feature-guide';
import { api } from '@/lib/api';
import type { ApiResponse } from '@/lib/types';
import { Sparkles, Users, PieChart, AlertCircle, Loader2, BarChart3 } from 'lucide-react';

interface Movie {
  id: number;
  title: string;
}

interface PsychographicSegment {
  name: string;
  percentage: number;
  characteristics: string[];
  engagementLevel: 'High' | 'Medium' | 'Low';
}

interface DemographicGroup {
  ageRange: string;
  percentage: number;
  gender: string;
  interests: string[];
}

interface AudienceDnaResponse {
  movieId: string;
  movieTitle: string;
  psychographicSegments: PsychographicSegment[];
  demographicBreakdown: DemographicGroup[];
  viewingHabits: {
    preferredPlatforms: { platform: string; percentage: number }[];
    watchingTime: { timeSlot: string; percentage: number }[];
    contentPreferences: string[];
  };
  marketingChannelRecommendations: {
    channel: string;
    effectiveness: number;
    reason: string;
    budgetAllocation: number;
  }[];
}

/** Shape returned in `{ success, data }` from Spring (AudienceDnaService.AudienceDnaResult). */
interface AudienceDnaResultDto {
  primaryAudience?: {
    ageRange?: string;
    interests?: string[];
    platforms?: string[];
    viewingHabits?: string;
    psychographicProfile?: string;
  };
  secondaryAudience?: {
    ageRange?: string;
    interests?: string[];
    platforms?: string[];
    viewingHabits?: string;
    psychographicProfile?: string;
  };
  psychographicTags?: string[];
  marketingChannels?: { channel: string; effectiveness: number; reasoning?: string }[];
}

function mapAudienceDnaDtoToViewModel(
  dto: AudienceDnaResultDto,
  movieTitle: string,
  movieId: string
): AudienceDnaResponse {
  const tags = dto.psychographicTags ?? [];
  const tagShare = tags.length ? Math.floor(100 / tags.length) : 0;
  const psychographicSegments: PsychographicSegment[] =
    tags.length > 0
      ? tags.map((name, i) => ({
          name,
          percentage:
            i === tags.length - 1 ? Math.max(0, 100 - tagShare * (tags.length - 1)) : tagShare,
          characteristics: [name],
          engagementLevel: (i === 0 ? 'High' : i < 3 ? 'Medium' : 'Low') as PsychographicSegment['engagementLevel'],
        }))
      : [
          {
            name: 'Core audience',
            percentage: 100,
            characteristics: [dto.primaryAudience?.psychographicProfile ?? 'Film audience'],
            engagementLevel: 'High',
          },
        ];

  const primary = dto.primaryAudience;
  const secondary = dto.secondaryAudience;
  const demographicBreakdown: DemographicGroup[] = [];
  if (primary) {
    demographicBreakdown.push({
      ageRange: primary.ageRange ?? 'Primary',
      percentage: 55,
      gender: 'Mixed',
      interests: primary.interests ?? [],
    });
  }
  if (secondary) {
    demographicBreakdown.push({
      ageRange: secondary.ageRange ?? 'Secondary',
      percentage: 45,
      gender: 'Mixed',
      interests: secondary.interests ?? [],
    });
  }
  if (demographicBreakdown.length === 0) {
    demographicBreakdown.push({
      ageRange: 'General',
      percentage: 100,
      gender: 'Mixed',
      interests: [],
    });
  }

  const platforms = primary?.platforms ?? [];
  const platPct = platforms.length ? Math.floor(100 / platforms.length) : 100;
  const preferredPlatforms = platforms.map((platform, i) => ({
    platform,
    percentage:
      i === platforms.length - 1 ? Math.max(0, 100 - platPct * (platforms.length - 1)) : platPct,
  }));

  const watchingTime = [
    { timeSlot: 'Prime time / evenings', percentage: 45 },
    { timeSlot: 'Weekends', percentage: 35 },
    { timeSlot: 'Commute / daytime', percentage: 20 },
  ];

  const contentPreferences = [...(primary?.interests ?? []), ...(secondary?.interests ?? [])].slice(0, 12);

  const channels = dto.marketingChannels ?? [];
  const effSum = channels.reduce((s, ch) => s + (ch.effectiveness || 0), 0) || 1;
  const marketingChannelRecommendations = channels.map((ch) => ({
    channel: ch.channel,
    effectiveness: ch.effectiveness,
    reason: ch.reasoning ?? '',
    budgetAllocation: Math.round(((ch.effectiveness || 0) / effSum) * 100),
  }));

  return {
    movieId,
    movieTitle,
    psychographicSegments,
    demographicBreakdown,
    viewingHabits: {
      preferredPlatforms: preferredPlatforms.length
        ? preferredPlatforms
        : [{ platform: 'Streaming & social', percentage: 100 }],
      watchingTime,
      contentPreferences: contentPreferences.length ? contentPreferences : ['Story-driven content'],
    },
    marketingChannelRecommendations: marketingChannelRecommendations.length
      ? marketingChannelRecommendations
      : [
          {
            channel: 'Digital',
            effectiveness: 0.85,
            reason: 'Reach core audience efficiently',
            budgetAllocation: 100,
          },
        ],
  };
}

const container = {
  hidden: { opacity: 0 },
  show: { opacity: 1, transition: { staggerChildren: 0.06 } },
};

const item = {
  hidden: { opacity: 0, y: 20 },
  show: { opacity: 1, y: 0 },
};

export default function AudienceDnaPage() {
  const [selectedMovieId, setSelectedMovieId] = useState<string>('');

  // Fetch available movies
  const { data: moviesData, isLoading: moviesLoading, error: moviesError } = useQuery({
    queryKey: ['movies-search'],
    queryFn: async () => {
      const response = await api.get<ApiResponse<Movie[]>>('/api/v1/analytics/movies/search', {
        params: { limit: 50 },
      });
      return response.success && response.data ? response.data : [];
    },
  });

  // Audience DNA analysis mutation
  const {
    mutate: analyzeAudienceDna,
    isPending,
    data: analysisData,
    error,
  } = useMutation({
    mutationFn: async () => {
      const response = await api.post<{
        success: boolean;
        data?: AudienceDnaResultDto;
        error?: string;
      }>(`/api/v1/audience-dna/analyze/${selectedMovieId}`, {});
      if (!response.success || !response.data) {
        throw new Error(response.error || 'Audience DNA analysis failed');
      }
      const movie = moviesData?.find((m) => String(m.id) === selectedMovieId);
      return mapAudienceDnaDtoToViewModel(
        response.data,
        movie?.title ?? 'Selected film',
        selectedMovieId
      );
    },
  });

  const handleAnalyze = (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedMovieId) return;
    analyzeAudienceDna();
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
          featureId="audience-dna"
          title="Audience DNA Profiler"
          description="Select any film to analyze to discover its audience psychographics, demographics, and best marketing channels. AI will analyze viewing habits and recommend optimal budget allocation across different platforms."
        />

        {/* Header */}
        <motion.div variants={item} className="mb-8">
          <div className="flex items-center gap-2 mb-2">
            <Sparkles className="w-5 h-5 text-[var(--mopo-accent)]" />
            <span className="text-sm font-medium text-[var(--mopo-text-secondary)]">AI Studio</span>
          </div>
          <h1 className="text-4xl font-bold text-[var(--mopo-text-primary)] mb-2">
            Audience DNA Profiler
          </h1>
          <p className="text-[var(--mopo-text-secondary)]">
            Discover the psychographic and demographic DNA of your film's core audience
          </p>
        </motion.div>

        <div className="grid lg:grid-cols-3 gap-6">
          {/* Form Card */}
          <motion.div variants={item} className="lg:col-span-1">
            <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
              <CardHeader>
                <CardTitle className="text-[var(--mopo-text-primary)]">Select Film</CardTitle>
              </CardHeader>
              <CardContent>
                <form onSubmit={handleAnalyze} className="space-y-4">
                  {/* Movie Selector */}
                  <div>
                    <label className="block text-sm font-medium text-[var(--mopo-text-primary)] mb-2">
                      Movie
                    </label>
                    {moviesLoading ? (
                      <Skeleton className="h-10 w-full" />
                    ) : moviesError ? (
                      <div className="rounded-lg bg-red-500/10 border border-red-500/20 px-3 py-2 text-xs text-red-400">
                        Failed to load movies. Please check the backend is running on port 8081.
                      </div>
                    ) : !moviesData || moviesData.length === 0 ? (
                      <div className="rounded-lg bg-yellow-500/10 border border-yellow-500/20 px-3 py-2 text-xs text-yellow-400">
                        No movies available. Import movies from TMDB first.
                      </div>
                    ) : (
                      <select
                        value={selectedMovieId}
                        onChange={(e) => setSelectedMovieId(e.target.value)}
                        className="w-full px-3 py-2 border border-[var(--mopo-border)] rounded-lg bg-[var(--mopo-input-bg)] text-[var(--mopo-text-primary)] placeholder-[var(--mopo-text-secondary)]"
                      >
                        <option value="">Select any film to analyze...</option>
                        {moviesData.map((movie) => (
                          <option key={movie.id} value={String(movie.id)}>
                            {movie.title}
                          </option>
                        ))}
                      </select>
                    )}
                  </div>

                  <Button
                    onClick={() => analyzeAudienceDna()}
                    disabled={!selectedMovieId || isPending}
                    className="w-full bg-[var(--mopo-primary)] hover:bg-[var(--mopo-primary)]/90 text-white"
                  >
                    {isPending ? (
                      <>
                        <Loader2 className="w-4 h-4 mr-2 animate-spin" />
                        Analyzing...
                      </>
                    ) : (
                      <>
                        <Users className="w-4 h-4 mr-2" />
                        Profile Audience DNA
                      </>
                    )}
                  </Button>

                  {analysisData && (
                    <div className="mt-6 p-4 rounded-lg bg-[var(--mopo-primary)]/10 border border-[var(--mopo-primary)]/30">
                      <p className="text-xs text-[var(--mopo-text-secondary)] mb-2">
                        Analysis for:
                      </p>
                      <p className="font-semibold text-[var(--mopo-text-primary)]">
                        {analysisData.movieTitle}
                      </p>
                    </div>
                  )}
                </form>
              </CardContent>
            </Card>
          </motion.div>

          {/* Results Section */}
          <motion.div variants={item} className="lg:col-span-2">
            {error && (
              <Card className="border-red-500/50 bg-red-500/10 mb-6">
                <CardContent className="pt-6 flex items-start gap-3">
                  <AlertCircle className="w-5 h-5 text-red-500 flex-shrink-0 mt-0.5" />
                  <div>
                    <p className="font-medium text-red-700">Analysis Error</p>
                    <p className="text-sm text-red-600">
                      {error instanceof Error ? error.message : 'Something went wrong. Please check the backend is running on port 8081'}
                    </p>
                  </div>
                </CardContent>
              </Card>
            )}

            {!analysisData ? (
              <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
                <CardContent className="pt-6">
                  <div className="text-center py-12">
                    <Users className="w-12 h-12 text-[var(--mopo-text-secondary)] mx-auto mb-3 opacity-50" />
                    <p className="text-[var(--mopo-text-secondary)]">
                      Select a movie to uncover its audience DNA profile
                    </p>
                  </div>
                </CardContent>
              </Card>
            ) : (
              <motion.div variants={container} initial="hidden" animate="show" className="space-y-6">
                {/* Psychographic Segments */}
                <motion.div variants={item}>
                  <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
                    <CardHeader>
                      <CardTitle className="text-[var(--mopo-text-primary)]">
                        Psychographic Segments
                      </CardTitle>
                    </CardHeader>
                    <CardContent className="space-y-4">
                      {analysisData.psychographicSegments.map((segment, idx) => (
                        <div
                          key={idx}
                          className="p-4 rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-bg-primary)]"
                        >
                          <div className="flex items-center justify-between mb-3">
                            <h4 className="font-medium text-[var(--mopo-text-primary)]">
                              {segment.name}
                            </h4>
                            <div className="flex items-center gap-2">
                              <span className="text-lg font-bold text-[var(--mopo-primary)]">
                                {segment.percentage}%
                              </span>
                              <Badge
                                variant={
                                  segment.engagementLevel === 'High'
                                    ? 'default'
                                    : segment.engagementLevel === 'Medium'
                                      ? 'warning'
                                      : 'secondary'
                                }
                              >
                                {segment.engagementLevel}
                              </Badge>
                            </div>
                          </div>
                          <div className="flex flex-wrap gap-1">
                            {segment.characteristics.map((char, cidx) => (
                              <Badge key={cidx} variant="secondary" className="text-xs">
                                {char}
                              </Badge>
                            ))}
                          </div>
                        </div>
                      ))}
                    </CardContent>
                  </Card>
                </motion.div>

                {/* Demographic Breakdown */}
                <motion.div variants={item}>
                  <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
                    <CardHeader>
                      <CardTitle className="text-[var(--mopo-text-primary)]">
                        Demographic Breakdown
                      </CardTitle>
                    </CardHeader>
                    <CardContent className="space-y-3">
                      {analysisData.demographicBreakdown.map((demo, idx) => (
                        <div
                          key={idx}
                          className="p-3 rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-bg-primary)]"
                        >
                          <div className="flex items-center justify-between mb-2">
                            <div>
                              <p className="font-medium text-[var(--mopo-text-primary)]">
                                {demo.ageRange}
                              </p>
                              <p className="text-xs text-[var(--mopo-text-secondary)]">
                                {demo.gender}
                              </p>
                            </div>
                            <span className="text-lg font-bold text-[var(--mopo-primary)]">
                              {demo.percentage}%
                            </span>
                          </div>
                          <div className="flex flex-wrap gap-1">
                            {demo.interests.slice(0, 4).map((interest, iidx) => (
                              <Badge key={iidx} variant="secondary" className="text-xs">
                                {interest}
                              </Badge>
                            ))}
                          </div>
                        </div>
                      ))}
                    </CardContent>
                  </Card>
                </motion.div>

                {/* Viewing Habits */}
                <motion.div variants={item}>
                  <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
                    <CardHeader>
                      <CardTitle className="text-[var(--mopo-text-primary)]">
                        Viewing Habits
                      </CardTitle>
                    </CardHeader>
                    <CardContent className="space-y-4">
                      <div>
                        <h4 className="font-medium text-[var(--mopo-text-primary)] mb-2">
                          Preferred Platforms
                        </h4>
                        <div className="space-y-2">
                          {analysisData.viewingHabits.preferredPlatforms.map((platform, idx) => (
                            <div key={idx} className="flex items-center justify-between">
                              <span className="text-sm text-[var(--mopo-text-primary)]">
                                {platform.platform}
                              </span>
                              <div className="flex items-center gap-2">
                                <div className="w-24 h-2 bg-[var(--mopo-border)] rounded-full overflow-hidden">
                                  <div
                                    className="h-full bg-[var(--mopo-primary)]"
                                    style={{ width: `${platform.percentage}%` }}
                                  />
                                </div>
                                <span className="text-xs text-[var(--mopo-text-secondary)] w-8 text-right">
                                  {platform.percentage}%
                                </span>
                              </div>
                            </div>
                          ))}
                        </div>
                      </div>

                      <div>
                        <h4 className="font-medium text-[var(--mopo-text-primary)] mb-2">
                          Peak Watching Times
                        </h4>
                        <div className="flex flex-wrap gap-2">
                          {analysisData.viewingHabits.watchingTime.map((time, idx) => (
                            <Badge key={idx} variant="secondary">
                              {time.timeSlot}: {time.percentage}%
                            </Badge>
                          ))}
                        </div>
                      </div>

                      <div>
                        <h4 className="font-medium text-[var(--mopo-text-primary)] mb-2">
                          Content Preferences
                        </h4>
                        <div className="flex flex-wrap gap-2">
                          {analysisData.viewingHabits.contentPreferences.map((pref, idx) => (
                            <Badge key={idx} variant="secondary">
                              {pref}
                            </Badge>
                          ))}
                        </div>
                      </div>
                    </CardContent>
                  </Card>
                </motion.div>

                {/* Marketing Channel Recommendations */}
                <motion.div variants={item}>
                  <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
                    <CardHeader>
                      <CardTitle className="text-[var(--mopo-text-primary)]">
                        Marketing Channel Recommendations
                      </CardTitle>
                    </CardHeader>
                    <CardContent className="space-y-3">
                      {analysisData.marketingChannelRecommendations.map((channel, idx) => (
                        <div
                          key={idx}
                          className="p-4 rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-bg-primary)]"
                        >
                          <div className="flex items-center justify-between mb-2">
                            <h4 className="font-medium text-[var(--mopo-text-primary)]">
                              {channel.channel}
                            </h4>
                            <Badge variant="default">
                              {Math.round(channel.effectiveness * 100)}% Effective
                            </Badge>
                          </div>
                          <p className="text-sm text-[var(--mopo-text-secondary)] mb-2">
                            {channel.reason}
                          </p>
                          <div className="flex items-center justify-between pt-2 border-t border-[var(--mopo-border)]">
                            <span className="text-xs text-[var(--mopo-text-secondary)]">
                              Budget Allocation
                            </span>
                            <span className="font-semibold text-[var(--mopo-primary)]">
                              {channel.budgetAllocation}%
                            </span>
                          </div>
                        </div>
                      ))}
                    </CardContent>
                  </Card>
                </motion.div>
              </motion.div>
            )}
          </motion.div>
        </div>
      </motion.div>
    </div>
  );
}
