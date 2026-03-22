'use client';

import { useState } from 'react';
import { useQuery, useMutation } from '@tanstack/react-query';
import { motion } from 'framer-motion';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Badge } from '@/components/ui/badge';
import { Skeleton } from '@/components/ui/skeleton';
import { FeatureGuide } from '@/components/feature-guide';
import { api } from '@/lib/api';
import { Sparkles, Megaphone, AlertCircle, Loader2, Download, Calendar, Target, TrendingUp } from 'lucide-react';

interface Movie {
  id: string;
  title: string;
}

interface TimelineWeek {
  week: number;
  focus: string;
  activities: string[];
}

interface MarketingBriefResponse {
  movieId: string;
  movieTitle: string;
  executiveSummary: string;
  targetAudience: {
    primary: string;
    secondary: string[];
    demographics: string;
    psychographics: string[];
  };
  channels: {
    channel: string;
    strategy: string;
    budget: number;
    expectedReach: string;
  }[];
  budgetAllocation: {
    digital: number;
    traditional: number;
    influencer: number;
    events: number;
    other: number;
  };
  keyPerformanceIndicators: {
    metric: string;
    target: string;
    baseline: string;
  }[];
  twelveWeekTimeline: TimelineWeek[];
  successCriteria: string[];
}

const container = {
  hidden: { opacity: 0 },
  show: { opacity: 1, transition: { staggerChildren: 0.06 } },
};

const item = {
  hidden: { opacity: 0, y: 20 },
  show: { opacity: 1, y: 0 },
};

export default function MarketingBriefPage() {
  const [selectedMovieId, setSelectedMovieId] = useState<string>('');
  const [campaignBudget, setCampaignBudget] = useState<number>(1000000);
  const [targetAudienceDesc, setTargetAudienceDesc] = useState<string>('');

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

  // Marketing brief generation mutation
  const {
    mutate: generateMarketingBrief,
    isPending,
    data: briefData,
    error,
  } = useMutation({
    mutationFn: async () => {
      const response = await api.post<MarketingBriefResponse>(
        `/api/v1/marketing-brief/generate/${selectedMovieId}`,
        {
          campaignBudget,
          targetAudienceDescription: targetAudienceDesc,
        }
      );
      return response;
    },
  });

  const handleGenerate = (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedMovieId) return;
    generateMarketingBrief();
  };

  const handleDownloadBrief = () => {
    if (!briefData) return;

    const content = `
MARKETING BRIEF
${briefData.movieTitle}

EXECUTIVE SUMMARY
${briefData.executiveSummary}

TARGET AUDIENCE
Primary: ${briefData.targetAudience.primary}
Secondary: ${briefData.targetAudience.secondary.join(', ')}
Demographics: ${briefData.targetAudience.demographics}
Psychographics: ${briefData.targetAudience.psychographics.join(', ')}

MARKETING CHANNELS
${briefData.channels.map((ch) => `- ${ch.channel}: $${ch.budget.toLocaleString()} | ${ch.strategy}`).join('\n')}

BUDGET ALLOCATION
Digital: ${briefData.budgetAllocation.digital}%
Traditional Media: ${briefData.budgetAllocation.traditional}%
Influencer Marketing: ${briefData.budgetAllocation.influencer}%
Events & Activations: ${briefData.budgetAllocation.events}%
Other: ${briefData.budgetAllocation.other}%

KEY PERFORMANCE INDICATORS
${briefData.keyPerformanceIndicators.map((kpi) => `- ${kpi.metric}: Target ${kpi.target} (Baseline: ${kpi.baseline})`).join('\n')}

12-WEEK CAMPAIGN TIMELINE
${briefData.twelveWeekTimeline.map((week) => `Week ${week.week}: ${week.focus}\nActivities: ${week.activities.join(', ')}`).join('\n\n')}

SUCCESS CRITERIA
${briefData.successCriteria.map((sc) => `- ${sc}`).join('\n')}
    `.trim();

    const blob = new Blob([content], { type: 'text/plain' });
    const url = window.URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `marketing-brief-${briefData.movieTitle.toLowerCase().replace(/\s+/g, '-')}.txt`;
    document.body.appendChild(a);
    a.click();
    window.URL.revokeObjectURL(url);
    document.body.removeChild(a);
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
          featureId="marketing-brief"
          title="Marketing Brief Generator"
          description="Select a movie, set your budget, and generate a comprehensive AI marketing strategy. Get a 12-week timeline, channel recommendations, KPIs, and budget allocation across digital, traditional, influencer, and event channels."
        />

        {/* Header */}
        <motion.div variants={item} className="mb-8">
          <div className="flex items-center gap-2 mb-2">
            <Sparkles className="w-5 h-5 text-[var(--mopo-accent)]" />
            <span className="text-sm font-medium text-[var(--mopo-text-secondary)]">AI Studio</span>
          </div>
          <h1 className="text-4xl font-bold text-[var(--mopo-text-primary)] mb-2">
            Marketing Brief Generator
          </h1>
          <p className="text-[var(--mopo-text-secondary)]">
            Generate comprehensive marketing strategies powered by AI
          </p>
        </motion.div>

        <div className="grid lg:grid-cols-4 gap-6">
          {/* Form Card */}
          <motion.div variants={item} className="lg:col-span-1">
            <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
              <CardHeader>
                <CardTitle className="text-[var(--mopo-text-primary)]">Campaign Details</CardTitle>
              </CardHeader>
              <CardContent>
                <form onSubmit={handleGenerate} className="space-y-4">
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

                  {/* Campaign Budget */}
                  <div>
                    <label className="block text-sm font-medium text-[var(--mopo-text-primary)] mb-2">
                      Campaign Budget ($)
                    </label>
                    <input
                      type="number"
                      value={campaignBudget}
                      onChange={(e) => setCampaignBudget(Number(e.target.value))}
                      className="w-full px-3 py-2 border border-[var(--mopo-border)] rounded-lg bg-[var(--mopo-input-bg)] text-[var(--mopo-text-primary)]"
                    />
                    <p className="text-xs text-[var(--mopo-text-secondary)] mt-1">
                      ${(campaignBudget / 1000000).toFixed(1)}M budget
                    </p>
                  </div>

                  {/* Target Audience Description */}
                  <div>
                    <label className="block text-sm font-medium text-[var(--mopo-text-primary)] mb-2">
                      Target Audience (Optional)
                    </label>
                    <textarea
                      value={targetAudienceDesc}
                      onChange={(e) => setTargetAudienceDesc(e.target.value)}
                      placeholder="e.g., Film enthusiasts, ages 18-45, interested in sci-fi..."
                      className="w-full px-3 py-2 border border-[var(--mopo-border)] rounded-lg bg-[var(--mopo-input-bg)] text-[var(--mopo-text-primary)] text-sm h-24 resize-none"
                    />
                  </div>

                  <Button
                    onClick={() => generateMarketingBrief()}
                    disabled={!selectedMovieId || isPending}
                    className="w-full bg-[var(--mopo-primary)] hover:bg-[var(--mopo-primary)]/90 text-white"
                  >
                    {isPending ? (
                      <>
                        <Loader2 className="w-4 h-4 mr-2 animate-spin" />
                        Generating...
                      </>
                    ) : (
                      <>
                        <Megaphone className="w-4 h-4 mr-2" />
                        Generate Brief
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
                    <p className="font-medium text-red-700">Generation Error</p>
                    <p className="text-sm text-red-600">
                      {error instanceof Error ? error.message : 'Something went wrong. Please check the backend is running on port 8081'}
                    </p>
                  </div>
                </CardContent>
              </Card>
            )}

            {!briefData ? (
              <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
                <CardContent className="pt-6">
                  <div className="text-center py-12">
                    <Megaphone className="w-12 h-12 text-[var(--mopo-text-secondary)] mx-auto mb-3 opacity-50" />
                    <p className="text-[var(--mopo-text-secondary)]">
                      Fill in the campaign details to generate a comprehensive marketing brief
                    </p>
                  </div>
                </CardContent>
              </Card>
            ) : (
              <motion.div variants={container} initial="hidden" animate="show" className="space-y-6">
                {/* Header with Download */}
                <motion.div variants={item}>
                  <Card className="border-[var(--mopo-border)] bg-gradient-to-r from-[var(--mopo-primary)]/10 to-[var(--mopo-accent)]/10">
                    <CardContent className="pt-6">
                      <div className="flex items-start justify-between">
                        <div>
                          <h2 className="text-2xl font-bold text-[var(--mopo-text-primary)] mb-2">
                            Marketing Brief: {briefData.movieTitle}
                          </h2>
                          <p className="text-[var(--mopo-text-secondary)]">
                            {briefData.executiveSummary}
                          </p>
                        </div>
                        <Button
                          onClick={handleDownloadBrief}
                          variant="outline"
                          className="border-[var(--mopo-primary)] text-[var(--mopo-primary)] hover:bg-[var(--mopo-primary)]/10"
                        >
                          <Download className="w-4 h-4 mr-2" />
                          Download
                        </Button>
                      </div>
                    </CardContent>
                  </Card>
                </motion.div>

                {/* Target Audience */}
                <motion.div variants={item}>
                  <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
                    <CardHeader>
                      <CardTitle className="flex items-center gap-2 text-[var(--mopo-text-primary)]">
                        <Target className="w-5 h-5" />
                        Target Audience
                      </CardTitle>
                    </CardHeader>
                    <CardContent className="space-y-4">
                      <div>
                        <p className="text-xs font-medium text-[var(--mopo-text-secondary)] uppercase mb-1">
                          Primary Audience
                        </p>
                        <p className="text-[var(--mopo-text-primary)]">
                          {briefData.targetAudience.primary}
                        </p>
                      </div>
                      <div>
                        <p className="text-xs font-medium text-[var(--mopo-text-secondary)] uppercase mb-2">
                          Secondary Audiences
                        </p>
                        <div className="flex flex-wrap gap-2">
                          {briefData.targetAudience.secondary.map((audience, idx) => (
                            <Badge key={idx} variant="secondary">
                              {audience}
                            </Badge>
                          ))}
                        </div>
                      </div>
                      <div>
                        <p className="text-xs font-medium text-[var(--mopo-text-secondary)] uppercase mb-1">
                          Demographics
                        </p>
                        <p className="text-sm text-[var(--mopo-text-primary)]">
                          {briefData.targetAudience.demographics}
                        </p>
                      </div>
                      <div>
                        <p className="text-xs font-medium text-[var(--mopo-text-secondary)] uppercase mb-2">
                          Psychographics
                        </p>
                        <div className="flex flex-wrap gap-2">
                          {briefData.targetAudience.psychographics.map((psycho, idx) => (
                            <Badge key={idx} variant="secondary">
                              {psycho}
                            </Badge>
                          ))}
                        </div>
                      </div>
                    </CardContent>
                  </Card>
                </motion.div>

                {/* Marketing Channels */}
                <motion.div variants={item}>
                  <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
                    <CardHeader>
                      <CardTitle className="flex items-center gap-2 text-[var(--mopo-text-primary)]">
                        <Megaphone className="w-5 h-5" />
                        Marketing Channels
                      </CardTitle>
                    </CardHeader>
                    <CardContent className="space-y-3">
                      {briefData.channels.map((channel, idx) => (
                        <div
                          key={idx}
                          className="p-4 rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-bg-primary)]"
                        >
                          <div className="flex items-center justify-between mb-2">
                            <h4 className="font-semibold text-[var(--mopo-text-primary)]">
                              {channel.channel}
                            </h4>
                            <Badge className="bg-[var(--mopo-primary)]">
                              ${(channel.budget / 1000).toFixed(0)}K
                            </Badge>
                          </div>
                          <p className="text-sm text-[var(--mopo-text-secondary)]">
                            {channel.strategy}
                          </p>
                          <p className="text-xs text-[var(--mopo-text-secondary)] mt-2">
                            Expected Reach: {channel.expectedReach}
                          </p>
                        </div>
                      ))}
                    </CardContent>
                  </Card>
                </motion.div>

                {/* Budget Allocation */}
                <motion.div variants={item}>
                  <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
                    <CardHeader>
                      <CardTitle className="flex items-center gap-2 text-[var(--mopo-text-primary)]">
                        <TrendingUp className="w-5 h-5" />
                        Budget Allocation
                      </CardTitle>
                    </CardHeader>
                    <CardContent>
                      <div className="space-y-3">
                        {[
                          { label: 'Digital', value: briefData.budgetAllocation.digital },
                          { label: 'Traditional Media', value: briefData.budgetAllocation.traditional },
                          {
                            label: 'Influencer Marketing',
                            value: briefData.budgetAllocation.influencer,
                          },
                          { label: 'Events & Activations', value: briefData.budgetAllocation.events },
                          { label: 'Other', value: briefData.budgetAllocation.other },
                        ].map((item, idx) => (
                          <div key={idx}>
                            <div className="flex items-center justify-between mb-1">
                              <span className="text-sm text-[var(--mopo-text-primary)]">
                                {item.label}
                              </span>
                              <span className="font-semibold text-[var(--mopo-primary)]">
                                {item.value}%
                              </span>
                            </div>
                            <div className="w-full h-2 bg-[var(--mopo-border)] rounded-full overflow-hidden">
                              <div
                                className="h-full bg-[var(--mopo-primary)]"
                                style={{ width: `${item.value}%` }}
                              />
                            </div>
                          </div>
                        ))}
                      </div>
                    </CardContent>
                  </Card>
                </motion.div>

                {/* KPIs */}
                <motion.div variants={item}>
                  <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
                    <CardHeader>
                      <CardTitle className="text-[var(--mopo-text-primary)]">
                        Key Performance Indicators
                      </CardTitle>
                    </CardHeader>
                    <CardContent className="space-y-2">
                      {briefData.keyPerformanceIndicators.map((kpi, idx) => (
                        <div
                          key={idx}
                          className="p-3 rounded border border-[var(--mopo-border)] bg-[var(--mopo-bg-primary)]"
                        >
                          <p className="font-medium text-[var(--mopo-text-primary)] mb-1">
                            {kpi.metric}
                          </p>
                          <div className="text-sm text-[var(--mopo-text-secondary)]">
                            Target: <span className="text-[var(--mopo-primary)] font-semibold">{kpi.target}</span> | Baseline:{' '}
                            <span className="font-semibold">{kpi.baseline}</span>
                          </div>
                        </div>
                      ))}
                    </CardContent>
                  </Card>
                </motion.div>

                {/* 12-Week Timeline */}
                <motion.div variants={item}>
                  <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
                    <CardHeader>
                      <CardTitle className="flex items-center gap-2 text-[var(--mopo-text-primary)]">
                        <Calendar className="w-5 h-5" />
                        12-Week Campaign Timeline
                      </CardTitle>
                    </CardHeader>
                    <CardContent>
                      <div className="space-y-4">
                        {briefData.twelveWeekTimeline.map((week, idx) => (
                          <div
                            key={idx}
                            className="p-4 rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-bg-primary)]"
                          >
                            <h4 className="font-semibold text-[var(--mopo-primary)] mb-2">
                              Week {week.week}: {week.focus}
                            </h4>
                            <ul className="text-sm text-[var(--mopo-text-secondary)] space-y-1">
                              {week.activities.map((activity, aidx) => (
                                <li key={aidx} className="flex items-start gap-2">
                                  <span className="text-[var(--mopo-primary)] mt-1">•</span>
                                  <span>{activity}</span>
                                </li>
                              ))}
                            </ul>
                          </div>
                        ))}
                      </div>
                    </CardContent>
                  </Card>
                </motion.div>

                {/* Success Criteria */}
                <motion.div variants={item}>
                  <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
                    <CardHeader>
                      <CardTitle className="text-[var(--mopo-text-primary)]">Success Criteria</CardTitle>
                    </CardHeader>
                    <CardContent>
                      <ul className="space-y-2">
                        {briefData.successCriteria.map((criterion, idx) => (
                          <li key={idx} className="flex items-start gap-3">
                            <span className="text-[var(--mopo-primary)] font-bold mt-0.5">✓</span>
                            <span className="text-[var(--mopo-text-primary)]">{criterion}</span>
                          </li>
                        ))}
                      </ul>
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
