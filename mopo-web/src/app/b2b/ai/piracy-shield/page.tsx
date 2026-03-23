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
import {
  Sparkles,
  Shield,
  AlertTriangle,
  AlertCircle,
  Loader2,
  TrendingDown,
  CheckCircle2,
  Clock,
} from 'lucide-react';

interface Movie {
  id: string;
  title: string;
}

interface VulnerabilityArea {
  area: string;
  riskLevel: 'Critical' | 'High' | 'Medium' | 'Low';
  description: string;
  mitigationSteps: string[];
}

interface PreventiveMeasure {
  measure: string;
  effectiveness: number;
  cost: 'Low' | 'Medium' | 'High';
  timeframe: string;
  description: string;
}

interface PiracyShieldResponse {
  movieId: string;
  movieTitle: string;
  overallRiskScore: number;
  riskLevel: 'Critical' | 'High' | 'Medium' | 'Low';
  assessmentDate: string;
  releaseDate: string;
  vulnerabilityAnalysis: VulnerabilityArea[];
  recommendedMeasures: PreventiveMeasure[];
  timelineRecommendations: {
    phase: string;
    description: string;
    daysBeforeRelease: number;
  }[];
  estimatedImpact: {
    metric: string;
    withoutMeasures: string;
    withMeasures: string;
    potentialSavings: string;
  }[];
}

const container = {
  hidden: { opacity: 0 },
  show: { opacity: 1, transition: { staggerChildren: 0.06 } },
};

const item = {
  hidden: { opacity: 0, y: 20 },
  show: { opacity: 1, y: 0 },
};

export default function PiracyShieldPage() {
  const [selectedMovieId, setSelectedMovieId] = useState<string>('');
  const [releaseDate, setReleaseDate] = useState<string>('');
  const [distributionChannels, setDistributionChannels] = useState<string[]>([]);

  // Fetch available movies
  const { data: moviesData, isLoading: moviesLoading, error: moviesError } = useQuery({
    queryKey: ['movies-search'],
    queryFn: async () => {
      const response = await api.get<{ data: Movie[] }>('/api/v1/analytics/movies/search', {
        params: { limit: 50 },
      });
      return response.data ?? [];
    },
  });

  // Piracy shield assessment mutation
  const {
    mutate: assessPiracyRisk,
    isPending,
    data: assessmentData,
    error,
  } = useMutation({
    mutationFn: async () => {
      const response = await api.post<{
        success: boolean;
        data?: PiracyShieldResponse;
        error?: string;
      }>(
        `/api/v1/piracy-shield/assess/${selectedMovieId}`,
        {
          releaseDate,
          distributionChannels,
        }
      );
      const payload = (response as { success?: boolean; data?: PiracyShieldResponse }).data
        ?? (response as unknown as PiracyShieldResponse);
      if (!payload || !payload.overallRiskScore) {
        throw new Error("Invalid assessment response from server");
      }
      return payload;
    },
  });

  const handleAssess = (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedMovieId || !releaseDate || distributionChannels.length === 0) {
      return;
    }
    assessPiracyRisk();
  };

  const channels = ['Theatrical', 'SVOD', 'TVOD', 'AVOD', 'Physical Media', 'International'];

  const getRiskColor = (level: string) => {
    switch (level) {
      case 'Critical':
        return 'bg-red-500';
      case 'High':
        return 'bg-orange-500';
      case 'Medium':
        return 'bg-yellow-500';
      case 'Low':
        return 'bg-green-500';
      default:
        return 'bg-gray-500';
    }
  };

  const getRiskTextColor = (level: string) => {
    switch (level) {
      case 'Critical':
        return 'text-red-600';
      case 'High':
        return 'text-orange-600';
      case 'Medium':
        return 'text-yellow-600';
      case 'Low':
        return 'text-green-600';
      default:
        return 'text-gray-600';
    }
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
          featureId="piracy-shield"
          title="Piracy Shield"
          description="Assess pre-release piracy risk and get a protection strategy for your film. Select a movie, release date, and distribution channels to analyze vulnerability areas and recommended preventive measures."
        />

        {/* Header */}
        <motion.div variants={item} className="mb-8">
          <div className="flex items-center gap-2 mb-2">
            <Sparkles className="w-5 h-5 text-[var(--mopo-accent)]" />
            <span className="text-sm font-medium text-[var(--mopo-text-secondary)]">AI Studio</span>
          </div>
          <h1 className="text-4xl font-bold text-[var(--mopo-text-primary)] mb-2">
            Piracy Shield
          </h1>
          <p className="text-[var(--mopo-text-secondary)]">
            Pre-release piracy risk assessment and prevention strategy
          </p>
        </motion.div>

        <div className="grid lg:grid-cols-4 gap-6">
          {/* Form Card */}
          <motion.div variants={item} className="lg:col-span-1">
            <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
              <CardHeader>
                <CardTitle className="text-[var(--mopo-text-primary)]">Assessment Setup</CardTitle>
              </CardHeader>
              <CardContent>
                <form onSubmit={handleAssess} className="space-y-4">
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
                        className="w-full px-3 py-2 border border-[var(--mopo-border)] rounded-lg bg-[var(--mopo-input-bg)] text-[var(--mopo-text-primary)]"
                      >
                        <option value="">Select any film to analyze...</option>
                        {moviesData.map((movie) => (
                          <option key={movie.id} value={movie.id}>
                            {movie.title}
                          </option>
                        ))}
                      </select>
                    )}
                  </div>

                  {/* Release Date */}
                  <div>
                    <label className="block text-sm font-medium text-[var(--mopo-text-primary)] mb-2">
                      Release Date
                    </label>
                    <input
                      type="date"
                      value={releaseDate}
                      onChange={(e) => setReleaseDate(e.target.value)}
                      className="w-full px-3 py-2 border border-[var(--mopo-border)] rounded-lg bg-[var(--mopo-input-bg)] text-[var(--mopo-text-primary)]"
                    />
                  </div>

                  {/* Distribution Channels */}
                  <div>
                    <label className="block text-sm font-medium text-[var(--mopo-text-primary)] mb-2">
                      Distribution Channels
                    </label>
                    <div className="space-y-2 max-h-48 overflow-y-auto">
                      {channels.map((channel) => (
                        <label key={channel} className="flex items-center gap-2">
                          <input
                            type="checkbox"
                            checked={distributionChannels.includes(channel)}
                            onChange={(e) => {
                              if (e.target.checked) {
                                setDistributionChannels([...distributionChannels, channel]);
                              } else {
                                setDistributionChannels(
                                  distributionChannels.filter((c) => c !== channel)
                                );
                              }
                            }}
                            className="rounded border-[var(--mopo-border)]"
                          />
                          <span className="text-sm text-[var(--mopo-text-primary)]">{channel}</span>
                        </label>
                      ))}
                    </div>
                  </div>

                  <Button
                    onClick={() => assessPiracyRisk()}
                    disabled={!selectedMovieId || !releaseDate || distributionChannels.length === 0 || isPending}
                    className="w-full bg-[var(--mopo-primary)] hover:bg-[var(--mopo-primary)]/90 text-white"
                  >
                    {isPending ? (
                      <>
                        <Loader2 className="w-4 h-4 mr-2 animate-spin" />
                        Assessing...
                      </>
                    ) : (
                      <>
                        <Shield className="w-4 h-4 mr-2" />
                        Run Assessment
                      </>
                    )}
                  </Button>
                </form>
              </CardContent>
            </Card>
          </motion.div>

          {/* Results Section */}
          <motion.div variants={item} className="lg:col-span-3">
            {error && (
              <Card className="border-red-500/50 bg-red-500/10 mb-6">
                <CardContent className="pt-6 flex items-start gap-3">
                  <AlertCircle className="w-5 h-5 text-red-500 flex-shrink-0 mt-0.5" />
                  <div>
                    <p className="font-medium text-red-700">Assessment Error</p>
                    <p className="text-sm text-red-600">
                      {error instanceof Error ? error.message : 'Something went wrong. Please check the backend is running on port 8081'}
                    </p>
                  </div>
                </CardContent>
              </Card>
            )}

            {!assessmentData ? (
              <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
                <CardContent className="pt-6">
                  <div className="text-center py-12">
                    <Shield className="w-12 h-12 text-[var(--mopo-text-secondary)] mx-auto mb-3 opacity-50" />
                    <p className="text-[var(--mopo-text-secondary)]">
                      Complete the form to run a piracy risk assessment
                    </p>
                  </div>
                </CardContent>
              </Card>
            ) : (
              <motion.div variants={container} initial="hidden" animate="show" className="space-y-6">
                {/* Risk Score Card */}
                <motion.div variants={item}>
                  <Card
                    className={`border-[var(--mopo-border)] ${getRiskColor(assessmentData.riskLevel)} bg-opacity-10`}
                  >
                    <CardContent className="pt-6">
                      <div className="text-center">
                        <div className="mb-4">
                          {assessmentData.riskLevel === 'Low' ? (
                            <CheckCircle2
                              className={`w-16 h-16 ${getRiskTextColor(assessmentData.riskLevel)} mx-auto`}
                            />
                          ) : (
                            <AlertTriangle
                              className={`w-16 h-16 ${getRiskTextColor(assessmentData.riskLevel)} mx-auto`}
                            />
                          )}
                        </div>
                        <h2 className="text-3xl font-bold text-[var(--mopo-text-primary)] mb-2">
                          Risk Score: {assessmentData.overallRiskScore}/100
                        </h2>
                        <Badge
                          className={`${getRiskColor(assessmentData.riskLevel)} text-white text-base px-4 py-2`}
                        >
                          {assessmentData.riskLevel} Risk
                        </Badge>
                        <p className="text-sm text-[var(--mopo-text-secondary)] mt-4">
                          Assessment Date: {assessmentData.assessmentDate}
                        </p>
                      </div>
                    </CardContent>
                  </Card>
                </motion.div>

                {/* Vulnerability Analysis */}
                <motion.div variants={item}>
                  <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
                    <CardHeader>
                      <CardTitle className="flex items-center gap-2 text-[var(--mopo-text-primary)]">
                        <AlertTriangle className="w-5 h-5" />
                        Vulnerability Analysis
                      </CardTitle>
                    </CardHeader>
                    <CardContent className="space-y-4">
                      {assessmentData.vulnerabilityAnalysis.map((vuln, idx) => (
                        <div
                          key={idx}
                          className="p-4 rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-bg-primary)]"
                        >
                          <div className="flex items-start justify-between mb-3">
                            <h4 className="font-semibold text-[var(--mopo-text-primary)]">
                              {vuln.area}
                            </h4>
                            <Badge
                              className={`${getRiskColor(vuln.riskLevel)} text-white text-xs`}
                            >
                              {vuln.riskLevel}
                            </Badge>
                          </div>
                          <p className="text-sm text-[var(--mopo-text-secondary)] mb-3">
                            {vuln.description}
                          </p>
                          <div>
                            <p className="text-xs font-medium text-[var(--mopo-text-secondary)] uppercase mb-2">
                              Mitigation Steps
                            </p>
                            <ul className="space-y-1">
                              {vuln.mitigationSteps.map((step, sidx) => (
                                <li key={sidx} className="text-xs text-[var(--mopo-text-secondary)] flex items-start gap-2">
                                  <span className="text-[var(--mopo-primary)] flex-shrink-0">→</span>
                                  <span>{step}</span>
                                </li>
                              ))}
                            </ul>
                          </div>
                        </div>
                      ))}
                    </CardContent>
                  </Card>
                </motion.div>

                {/* Preventive Measures */}
                <motion.div variants={item}>
                  <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
                    <CardHeader>
                      <CardTitle className="flex items-center gap-2 text-[var(--mopo-text-primary)]">
                        <CheckCircle2 className="w-5 h-5" />
                        Recommended Preventive Measures
                      </CardTitle>
                    </CardHeader>
                    <CardContent className="space-y-3">
                      {assessmentData.recommendedMeasures.map((measure, idx) => (
                        <div
                          key={idx}
                          className="p-4 rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-bg-primary)]"
                        >
                          <div className="flex items-start justify-between mb-2">
                            <h4 className="font-semibold text-[var(--mopo-text-primary)]">
                              {measure.measure}
                            </h4>
                            <Badge variant="secondary">{Math.round(measure.effectiveness * 100)}% Effective</Badge>
                          </div>
                          <p className="text-sm text-[var(--mopo-text-secondary)] mb-3">
                            {measure.description}
                          </p>
                          <div className="flex gap-3 text-xs">
                            <div className="flex items-center gap-1">
                              <span className="text-[var(--mopo-text-secondary)]">Cost:</span>
                              <Badge
                                variant={
                                  measure.cost === 'Low'
                                    ? 'success'
                                    : measure.cost === 'Medium'
                                      ? 'warning'
                                      : 'danger'
                                }
                              >
                                {measure.cost}
                              </Badge>
                            </div>
                            <div className="flex items-center gap-1">
                              <Clock className="w-3 h-3 text-[var(--mopo-text-secondary)]" />
                              <span className="text-[var(--mopo-text-secondary)]">{measure.timeframe}</span>
                            </div>
                          </div>
                        </div>
                      ))}
                    </CardContent>
                  </Card>
                </motion.div>

                {/* Implementation Timeline */}
                <motion.div variants={item}>
                  <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
                    <CardHeader>
                      <CardTitle className="flex items-center gap-2 text-[var(--mopo-text-primary)]">
                        <Clock className="w-5 h-5" />
                        Implementation Timeline
                      </CardTitle>
                    </CardHeader>
                    <CardContent className="space-y-3">
                      {assessmentData.timelineRecommendations.map((timeline, idx) => (
                        <div
                          key={idx}
                          className="p-4 rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-bg-primary)]"
                        >
                          <div className="flex items-start justify-between mb-2">
                            <h4 className="font-semibold text-[var(--mopo-text-primary)]">
                              {timeline.phase}
                            </h4>
                            <Badge variant="secondary">
                              {timeline.daysBeforeRelease} days before
                            </Badge>
                          </div>
                          <p className="text-sm text-[var(--mopo-text-secondary)]">
                            {timeline.description}
                          </p>
                        </div>
                      ))}
                    </CardContent>
                  </Card>
                </motion.div>

                {/* Estimated Impact */}
                <motion.div variants={item}>
                  <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
                    <CardHeader>
                      <CardTitle className="flex items-center gap-2 text-[var(--mopo-text-primary)]">
                        <TrendingDown className="w-5 h-5" />
                        Estimated Impact with Preventive Measures
                      </CardTitle>
                    </CardHeader>
                    <CardContent className="space-y-3">
                      {assessmentData.estimatedImpact.map((impact, idx) => (
                        <div
                          key={idx}
                          className="p-4 rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-bg-primary)]"
                        >
                          <h4 className="font-semibold text-[var(--mopo-text-primary)] mb-3">
                            {impact.metric}
                          </h4>
                          <div className="grid grid-cols-3 gap-2 text-sm">
                            <div>
                              <p className="text-xs text-[var(--mopo-text-secondary)] uppercase mb-1">
                                Without Measures
                              </p>
                              <p className="font-semibold text-[var(--mopo-text-primary)]">
                                {impact.withoutMeasures}
                              </p>
                            </div>
                            <div>
                              <p className="text-xs text-[var(--mopo-text-secondary)] uppercase mb-1">
                                With Measures
                              </p>
                              <p className="font-semibold text-green-600">{impact.withMeasures}</p>
                            </div>
                            <div>
                              <p className="text-xs text-[var(--mopo-text-secondary)] uppercase mb-1">
                                Potential Savings
                              </p>
                              <p className="font-semibold text-[var(--mopo-primary)]">
                                {impact.potentialSavings}
                              </p>
                            </div>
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
