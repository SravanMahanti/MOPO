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
import type { ApiResponse } from '@/lib/types';
import { Sparkles, Megaphone, AlertCircle, Loader2, Download, Calendar, Target, TrendingUp } from 'lucide-react';

interface Movie {
  id: number;
  title: string;
  releaseDate?: string;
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

type MarketingBriefApiBody = {
  success?: boolean;
  error?: string;
  message?: string;
  data?: {
    id?: number;
    movie?: { id?: number; title?: string };
    briefJson?: string;
  };
};

function parseMarketingBriefResponse(
  apiBody: MarketingBriefApiBody,
  fallbackTitle: string,
  fallbackMovieId: string,
  campaignBudget: number
): MarketingBriefResponse {
  if (!apiBody.success || !apiBody.data) {
    throw new Error(apiBody.error || 'Brief generation failed');
  }
  const { data } = apiBody;
  let parsed: Record<string, unknown> = {};
  if (data.briefJson) {
    try {
      parsed = JSON.parse(data.briefJson) as Record<string, unknown>;
    } catch {
      parsed = {};
    }
  }

  const movieTitle = data.movie?.title ?? fallbackTitle;
  const movieId = String(data.movie?.id ?? fallbackMovieId);
  const exec = typeof parsed.executiveSummary === 'string' ? parsed.executiveSummary : '';

  const ta = parsed.targetAudience as Record<string, unknown> | undefined;
  const primaryObj = ta?.primary as Record<string, unknown> | undefined;
  const secondaryObj = ta?.secondary as Record<string, unknown> | undefined;
  const primaryStr =
    typeof primaryObj?.description === 'string'
      ? primaryObj.description
      : typeof ta?.primary === 'string'
        ? ta.primary
        : 'Primary audience';
  const secondaryList = Array.isArray(secondaryObj?.interests)
    ? (secondaryObj!.interests as string[])
    : Array.isArray(ta?.secondary)
      ? (ta!.secondary as string[])
      : [];
  const demographics = typeof primaryObj?.ageRange === 'string' ? primaryObj.ageRange : 'Varied';
  const psychographics = Array.isArray(primaryObj?.interests)
    ? (primaryObj!.interests as string[])
    : [];

  const channelStrategy = Array.isArray(parsed.channelStrategy) ? parsed.channelStrategy : [];
  const channels = channelStrategy.map((raw: unknown) => {
    const c = raw as Record<string, unknown>;
    const pct = typeof c.budget_pct === 'number' ? c.budget_pct : Number(c.budget_pct) || 0;
    const tactics = Array.isArray(c.tactics) ? (c.tactics as string[]).join(', ') : '';
    return {
      channel: String(c.channel ?? 'Channel'),
      strategy: tactics,
      budget: Math.round((campaignBudget * pct) / 100),
      expectedReach: String(c.timing ?? ''),
    };
  });

  const ba = parsed.budgetAllocation as Record<string, unknown> | undefined;
  const breakdown = Array.isArray(ba?.breakdown) ? (ba!.breakdown as Record<string, unknown>[]) : [];
  const totalFromApi = typeof ba?.total === 'number' ? ba.total : campaignBudget;

  const sumAmountFor = (re: RegExp) =>
    breakdown
      .filter((b) => re.test(String(b.category ?? '')))
      .reduce((s, b) => s + (Number(b.amount) || 0), 0);

  const roundPct = (amt: number) =>
    totalFromApi > 0 ? Math.max(0, Math.round((amt / totalFromApi) * 100)) : 0;

  let digital = roundPct(sumAmountFor(/digital|social|paid social|platform/i));
  let traditional = roundPct(sumAmountFor(/traditional|tv|radio|theatrical campaign/i));
  let influencer = roundPct(sumAmountFor(/influencer|creator/i));
  let events = roundPct(sumAmountFor(/events|premieres|activations/i));
  let other = roundPct(sumAmountFor(/pr|press|analytics|content production|monitoring/i));

  if (digital + traditional + influencer + events + other === 0) {
    digital = 30;
    traditional = 25;
    influencer = 15;
    events = 10;
    other = 20;
  } else {
    const s = digital + traditional + influencer + events + other;
    if (s > 0 && s !== 100) {
      const f = 100 / s;
      digital = Math.round(digital * f);
      traditional = Math.round(traditional * f);
      influencer = Math.round(influencer * f);
      events = Math.round(events * f);
      other = Math.max(0, 100 - digital - traditional - influencer - events);
    }
  }

  const kpisRaw = Array.isArray(parsed.kpis) ? parsed.kpis : [];
  const keyPerformanceIndicators = kpisRaw.map((raw: unknown) => {
    const k = raw as Record<string, unknown>;
    return {
      metric: String(k.metric ?? ''),
      target: String(k.target ?? ''),
      baseline: String(k.measurement ?? ''),
    };
  });

  const timelineRaw = Array.isArray(parsed.timeline) ? parsed.timeline : [];
  const twelveWeekTimeline: TimelineWeek[] = timelineRaw.map((raw: unknown, idx: number) => {
    const t = raw as Record<string, unknown>;
    const activities = Array.isArray(t.activities) ? (t.activities as string[]) : [];
    return {
      week: idx + 1,
      focus: String(t.phase ?? `Phase ${idx + 1}`),
      activities: activities.length ? activities : [String(t.weeks ?? 'TBD')],
    };
  });

  const successCriteria: string[] = [];
  if (typeof parsed.competitivePositioning === 'string') {
    successCriteria.push(parsed.competitivePositioning);
  }
  if (successCriteria.length === 0) {
    successCriteria.push('Execute a coordinated campaign across primary channels.');
  }

  return {
    movieId,
    movieTitle,
    executiveSummary: exec || 'Marketing brief generated.',
    targetAudience: {
      primary: primaryStr,
      secondary: secondaryList.length ? secondaryList : ['Broad film audience'],
      demographics,
      psychographics: psychographics.length ? psychographics : secondaryList.slice(0, 4),
    },
    channels: channels.length
      ? channels
      : [
          {
            channel: 'Multi-channel',
            strategy: 'See executive summary and detailed plan in brief JSON.',
            budget: campaignBudget,
            expectedReach: 'Pre-release through opening',
          },
        ],
    budgetAllocation: { digital, traditional, influencer, events, other },
    keyPerformanceIndicators: keyPerformanceIndicators.length
      ? keyPerformanceIndicators
      : [{ metric: 'Awareness', target: 'TBD', baseline: 'Set after media plan' }],
    twelveWeekTimeline: twelveWeekTimeline.length
      ? twelveWeekTimeline
      : [{ week: 1, focus: 'Campaign kickoff', activities: ['Finalize creative', 'Book media'] }],
    successCriteria,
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

export default function MarketingBriefPage() {
  const [selectedMovieId, setSelectedMovieId] = useState<string>('');
  const [campaignBudget, setCampaignBudget] = useState<number>(1000000);
  const [targetAudienceDesc, setTargetAudienceDesc] = useState<string>('');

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

  // Marketing brief generation mutation
  const {
    mutate: generateMarketingBrief,
    isPending,
    data: briefData,
    error,
  } = useMutation({
    mutationFn: async () => {
      const movie = moviesData?.find((m) => String(m.id) === selectedMovieId);
      const releaseRaw = movie?.releaseDate?.trim();
      const releaseDate =
        releaseRaw && releaseRaw.length >= 8
          ? releaseRaw.slice(0, 10)
          : '2025-12-01';

      const body = {
        budget: campaignBudget,
        targetRegions: ['United States', 'India'],
        releaseDate,
        distributionType: 'THEATRICAL' as const,
      };

      const response = await api.post<MarketingBriefApiBody>(
        `/api/v1/marketing-brief/generate/${selectedMovieId}`,
        body
      );

      return parseMarketingBriefResponse(
        response,
        movie?.title ?? 'Film',
        selectedMovieId,
        campaignBudget
      );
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
                          <option key={movie.id} value={String(movie.id)}>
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
                    type="submit"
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
