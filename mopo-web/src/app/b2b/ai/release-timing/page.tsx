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
import { Sparkles, Calendar, TrendingUp, AlertCircle, Loader2 } from 'lucide-react';

interface Movie {
  id: string;
  title: string;
  releaseDate: string;
}

interface ReleaseTimingResponse {
  movieId: string;
  movieTitle: string;
  recommendedWindows: Array<{
    window: string;
    confidence: number;
    reason: string;
  }>;
  competitionAnalysis: {
    majorReleases: string[];
    lowCompetitionPeriods: string[];
  };
  seasonalFactors: {
    season: string;
    impact: string;
    recommendation: string;
  }[];
  optimalReleaseDate: string;
}

const container = {
  hidden: { opacity: 0 },
  show: { opacity: 1, transition: { staggerChildren: 0.06 } },
};

const item = {
  hidden: { opacity: 0, y: 20 },
  show: { opacity: 1, y: 0 },
};

export default function ReleaseTimingPage() {
  const [selectedMovieId, setSelectedMovieId] = useState<string>('');
  const [selectedMarkets, setSelectedMarkets] = useState<string[]>([]);
  const [budgetRange, setBudgetRange] = useState<{ min: number; max: number }>({
    min: 0,
    max: 100,
  });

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

  // Release timing analysis mutation
  const { mutate: analyzeReleaseTiming, isPending, data: analysisData, error } = useMutation({
    mutationFn: async () => {
      const response = await api.post<ReleaseTimingResponse>('/api/v1/release-timing/analyze', {
        movieId: selectedMovieId,
        targetMarkets: selectedMarkets,
        budgetRange,
      });
      return response;
    },
  });

  const handleAnalyze = (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedMovieId || selectedMarkets.length === 0) {
      return;
    }
    analyzeReleaseTiming();
  };

  const markets = ['North America', 'Europe', 'Asia Pacific', 'Latin America', 'MENA'];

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
          featureId="release-timing"
          title="Release Timing Optimizer"
          description="Find the optimal release window for your film based on competition and market analysis. Select target markets and budget range to get AI recommendations for seasonal release strategies and competitive positioning."
        />

        {/* Header */}
        <motion.div variants={item} className="mb-8">
          <div className="flex items-center gap-2 mb-2">
            <Sparkles className="w-5 h-5 text-[var(--mopo-accent)]" />
            <span className="text-sm font-medium text-[var(--mopo-text-secondary)]">AI Studio</span>
          </div>
          <h1 className="text-4xl font-bold text-[var(--mopo-text-primary)] mb-2">
            Release Timing Optimizer
          </h1>
          <p className="text-[var(--mopo-text-secondary)]">
            Analyze optimal release windows for your film across global markets
          </p>
        </motion.div>

        <div className="grid lg:grid-cols-3 gap-6">
          {/* Form Card */}
          <motion.div variants={item} className="lg:col-span-1">
            <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
              <CardHeader>
                <CardTitle className="text-[var(--mopo-text-primary)]">Analysis Parameters</CardTitle>
              </CardHeader>
              <CardContent>
                <form onSubmit={handleAnalyze} className="space-y-4">
                  {/* Movie Selector */}
                  <div>
                    <label className="block text-sm font-medium text-[var(--mopo-text-primary)] mb-2">
                      Select Movie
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
                          <option key={movie.id} value={movie.id}>
                            {movie.title}
                          </option>
                        ))}
                      </select>
                    )}
                  </div>

                  {/* Target Markets */}
                  <div>
                    <label className="block text-sm font-medium text-[var(--mopo-text-primary)] mb-2">
                      Target Markets
                    </label>
                    <div className="space-y-2">
                      {markets.map((market) => (
                        <label key={market} className="flex items-center gap-2">
                          <input
                            type="checkbox"
                            checked={selectedMarkets.includes(market)}
                            onChange={(e) => {
                              if (e.target.checked) {
                                setSelectedMarkets([...selectedMarkets, market]);
                              } else {
                                setSelectedMarkets(
                                  selectedMarkets.filter((m) => m !== market)
                                );
                              }
                            }}
                            className="rounded border-[var(--mopo-border)]"
                          />
                          <span className="text-sm text-[var(--mopo-text-primary)]">{market}</span>
                        </label>
                      ))}
                    </div>
                  </div>

                  {/* Budget Range */}
                  <div>
                    <label className="block text-sm font-medium text-[var(--mopo-text-primary)] mb-2">
                      Budget Range ($ Millions)
                    </label>
                    <div className="space-y-2">
                      <input
                        type="number"
                        value={budgetRange.min}
                        onChange={(e) =>
                          setBudgetRange({ ...budgetRange, min: Number(e.target.value) })
                        }
                        placeholder="Min"
                        className="w-full px-3 py-2 border border-[var(--mopo-border)] rounded-lg bg-[var(--mopo-input-bg)] text-[var(--mopo-text-primary)]"
                      />
                      <input
                        type="number"
                        value={budgetRange.max}
                        onChange={(e) =>
                          setBudgetRange({ ...budgetRange, max: Number(e.target.value) })
                        }
                        placeholder="Max"
                        className="w-full px-3 py-2 border border-[var(--mopo-border)] rounded-lg bg-[var(--mopo-input-bg)] text-[var(--mopo-text-primary)]"
                      />
                    </div>
                  </div>

                  <Button
                    onClick={() => analyzeReleaseTiming()}
                    disabled={!selectedMovieId || selectedMarkets.length === 0 || isPending}
                    className="w-full bg-[var(--mopo-primary)] hover:bg-[var(--mopo-primary)]/90 text-white"
                  >
                    {isPending ? (
                      <>
                        <Loader2 className="w-4 h-4 mr-2 animate-spin" />
                        Analyzing...
                      </>
                    ) : (
                      <>
                        <TrendingUp className="w-4 h-4 mr-2" />
                        Analyze Release Timing
                      </>
                    )}
                  </Button>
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
                    <Calendar className="w-12 h-12 text-[var(--mopo-text-secondary)] mx-auto mb-3 opacity-50" />
                    <p className="text-[var(--mopo-text-secondary)]">
                      Select a movie and markets to analyze optimal release timing
                    </p>
                  </div>
                </CardContent>
              </Card>
            ) : (
              <motion.div variants={container} initial="hidden" animate="show" className="space-y-6">
                {/* Optimal Release Date */}
                <motion.div variants={item}>
                  <StatCard
                    label="Optimal Release Date"
                    value={analysisData.optimalReleaseDate}
                    icon={Calendar}
                    className="bg-[var(--mopo-primary)] text-white"
                  />
                </motion.div>

                {/* Recommended Windows */}
                <motion.div variants={item}>
                  <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
                    <CardHeader>
                      <CardTitle className="text-[var(--mopo-text-primary)]">
                        Recommended Release Windows
                      </CardTitle>
                    </CardHeader>
                    <CardContent className="space-y-3">
                      {analysisData.recommendedWindows.map((window, idx) => (
                        <div key={idx} className="p-3 rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-bg-primary)]">
                          <div className="flex items-center justify-between mb-2">
                            <h4 className="font-medium text-[var(--mopo-text-primary)]">
                              {window.window}
                            </h4>
                            <Badge
                              variant={
                                window.confidence > 0.7
                                  ? 'success'
                                  : window.confidence > 0.4
                                    ? 'warning'
                                    : 'secondary'
                              }
                            >
                              {Math.round(window.confidence * 100)}% Confidence
                            </Badge>
                          </div>
                          <p className="text-sm text-[var(--mopo-text-secondary)]">
                            {window.reason}
                          </p>
                        </div>
                      ))}
                    </CardContent>
                  </Card>
                </motion.div>

                {/* Competition Analysis */}
                <motion.div variants={item}>
                  <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
                    <CardHeader>
                      <CardTitle className="text-[var(--mopo-text-primary)]">
                        Competition Analysis
                      </CardTitle>
                    </CardHeader>
                    <CardContent className="space-y-4">
                      <div>
                        <h4 className="font-medium text-[var(--mopo-text-primary)] mb-2">
                          Major Releases to Avoid
                        </h4>
                        <div className="flex flex-wrap gap-2">
                          {analysisData.competitionAnalysis.majorReleases.map((release, idx) => (
                            <Badge key={idx} variant="secondary">
                              {release}
                            </Badge>
                          ))}
                        </div>
                      </div>
                      <div>
                        <h4 className="font-medium text-[var(--mopo-text-primary)] mb-2">
                          Low Competition Periods
                        </h4>
                        <div className="flex flex-wrap gap-2">
                          {analysisData.competitionAnalysis.lowCompetitionPeriods.map(
                            (period, idx) => (
                              <Badge key={idx} variant="default">
                                {period}
                              </Badge>
                            )
                          )}
                        </div>
                      </div>
                    </CardContent>
                  </Card>
                </motion.div>

                {/* Seasonal Factors */}
                <motion.div variants={item}>
                  <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
                    <CardHeader>
                      <CardTitle className="text-[var(--mopo-text-primary)]">
                        Seasonal Factors
                      </CardTitle>
                    </CardHeader>
                    <CardContent className="space-y-3">
                      {analysisData.seasonalFactors.map((factor, idx) => (
                        <div key={idx} className="p-3 rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-bg-primary)]">
                          <h4 className="font-medium text-[var(--mopo-text-primary)] mb-1">
                            {factor.season}
                          </h4>
                          <p className="text-sm text-[var(--mopo-text-secondary)] mb-2">
                            {factor.impact}
                          </p>
                          <p className="text-sm font-medium text-[var(--mopo-accent)]">
                            {factor.recommendation}
                          </p>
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
