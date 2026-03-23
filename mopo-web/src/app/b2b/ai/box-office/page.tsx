"use client";

import { useState, useMemo } from "react";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { motion } from "framer-motion";
import {
  Zap, Film, DollarSign, TrendingUp, MapPin, AlertCircle,
  Star, Check, Sparkles, Search, ChevronDown
} from "lucide-react";
import { api } from "@/lib/api";
import type { ApiResponse, PagedResponse } from "@/lib/types";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Skeleton } from "@/components/ui/skeleton";
import { Input } from "@/components/ui/input";
import { cn } from "@/lib/utils";
import { FeatureGuide } from "@/components/feature-guide";

interface Movie {
  id: number;
  title: string;
  posterUrl?: string;
  year?: number;
}

interface BoxOfficePrediction {
  movieId: number;
  movieTitle: string;
  openingWeekend: number;
  domesticTotal: number;
  worldwideTotal: number;
  confidence: number;
  marketBreakdown: MarketBreakdown[];
  comparableFilms: ComparableFilm[];
  riskFactors: RiskFactor[];
  strengths: Strength[];
}

interface MarketBreakdown {
  territory: string;
  predictedGross: number;
  percentageOfWorldwide: number;
}

interface ComparableFilm {
  title: string;
  posterUrl?: string;
  actualBoxOffice: number;
  year?: number;
  similarity: number;
}

interface RiskFactor {
  factor: string;
  severity: "low" | "medium" | "high";
}

interface Strength {
  strength: string;
  confidence: number;
}

/**
 * Backend {@link com.mopo.dto.BoxOfficePredictionDto} uses @JsonProperty snake_case
 * and different shapes (e.g. comparable_films as string[], market_breakdown as map).
 * Normalize so the UI never calls .map/.slice on undefined.
 */
function mapApiToBoxOfficePrediction(
  raw: unknown,
  fallbackMovie: Movie | null
): BoxOfficePrediction | null {
  if (raw == null || typeof raw !== "object") return null;
  const r = raw as Record<string, unknown>;

  const num = (a: unknown, b?: unknown) => {
    const v = a ?? b;
    return typeof v === "number" && !Number.isNaN(v) ? v : Number(v) || 0;
  };

  const openingWeekend = num(
    r.predicted_opening_weekend,
    r.predictedOpeningWeekend
  );
  const domesticTotal = num(r.predicted_domestic_total, r.predictedDomesticTotal);
  const worldwideTotal = num(
    r.predicted_worldwide_total,
    r.predictedWorldwideTotal
  );
  const confidence = Math.round(
    num(r.confidence_score ?? r.confidenceScore ?? r.confidence)
  );

  const comparableRaw = r.comparable_films ?? r.comparableFilms;
  let comparableFilms: ComparableFilm[] = [];
  if (Array.isArray(comparableRaw)) {
    comparableFilms = comparableRaw.map((item) => {
      if (typeof item === "string") {
        return {
          title: item,
          actualBoxOffice: 0,
          similarity: 0.5,
        };
      }
      if (item && typeof item === "object") {
        const o = item as Record<string, unknown>;
        return {
          title: String(o.title ?? ""),
          posterUrl: o.posterUrl as string | undefined,
          actualBoxOffice: num(o.actualBoxOffice),
          year: o.year != null ? Number(o.year) : undefined,
          similarity: num(o.similarity, 0.5),
        };
      }
      return {
        title: "",
        actualBoxOffice: 0,
        similarity: 0,
      };
    });
  }

  const risksRaw = r.key_risk_factors ?? r.keyRiskFactors ?? r.riskFactors;
  const riskFactors: RiskFactor[] = Array.isArray(risksRaw)
    ? risksRaw.map((item) => {
        if (typeof item === "string") {
          return { factor: item, severity: "medium" as const };
        }
        if (item && typeof item === "object") {
          const o = item as Record<string, unknown>;
          const sev = String(o.severity ?? "medium").toLowerCase();
          const severity =
            sev === "high" || sev === "low" ? sev : ("medium" as const);
          return {
            factor: String(o.factor ?? ""),
            severity,
          };
        }
        return { factor: "", severity: "low" as const };
      })
    : [];

  const strengthsRaw = r.key_strengths ?? r.keyStrengths ?? r.strengths;
  const strengths: Strength[] = Array.isArray(strengthsRaw)
    ? strengthsRaw.map((item) => {
        if (typeof item === "string") {
          return { strength: item, confidence: 10 };
        }
        if (item && typeof item === "object") {
          const o = item as Record<string, unknown>;
          return {
            strength: String(o.strength ?? ""),
            confidence: Math.round(num(o.confidence, 10)),
          };
        }
        return { strength: "", confidence: 0 };
      })
    : [];

  const mbRaw = r.market_breakdown ?? r.marketBreakdown;
  let marketBreakdown: MarketBreakdown[] = [];
  if (mbRaw && typeof mbRaw === "object" && !Array.isArray(mbRaw)) {
    const mapObj = mbRaw as Record<string, unknown>;
    const entries = Object.entries(mapObj);
    const total = entries.reduce(
      (s, [, v]) => s + num(v),
      0
    ) || 1;
    marketBreakdown = entries.map(([territory, v]) => {
      const predictedGross = num(v);
      return {
        territory,
        predictedGross,
        percentageOfWorldwide: (predictedGross / total) * 100,
      };
    });
  } else if (Array.isArray(mbRaw)) {
    marketBreakdown = (mbRaw as Record<string, unknown>[]).map((row) => ({
      territory: String(row.territory ?? ""),
      predictedGross: num(row.predictedGross),
      percentageOfWorldwide: num(row.percentageOfWorldwide),
    }));
  }

  return {
    movieId: num(r.movieId, fallbackMovie?.id ?? 0),
    movieTitle: String(
      r.movieTitle ?? r.movie_title ?? fallbackMovie?.title ?? ""
    ),
    openingWeekend,
    domesticTotal,
    worldwideTotal,
    confidence,
    marketBreakdown,
    comparableFilms,
    riskFactors,
    strengths,
  };
}

const MARKETS = [
  { code: "US", label: "United States" },
  { code: "UK", label: "United Kingdom" },
  { code: "IN", label: "India" },
  { code: "CN", label: "China" },
  { code: "JP", label: "Japan" },
  { code: "KR", label: "South Korea" },
  { code: "FR", label: "France" },
  { code: "DE", label: "Germany" },
  { code: "AU", label: "Australia" },
  { code: "BR", label: "Brazil" },
];

const container = {
  hidden: { opacity: 0 },
  show: {
    opacity: 1,
    transition: { staggerChildren: 0.08 },
  },
};

const item = {
  hidden: { opacity: 0, y: 20 },
  show: { opacity: 1, y: 0 },
};

function ConfidenceGauge({ confidence }: { confidence: number }) {
  const colors = [
    { min: 0, max: 33, color: "text-red-400", bg: "bg-red-500/20" },
    { min: 33, max: 66, color: "text-yellow-400", bg: "bg-yellow-500/20" },
    { min: 66, max: 100, color: "text-green-400", bg: "bg-green-500/20" },
  ];

  const range = colors.find((c) => confidence >= c.min && confidence <= c.max) || colors[0];

  return (
    <div className="text-center space-y-2">
      <div className={cn("inline-block", range.bg, "rounded-full p-4")}>
        <p className={cn("text-2xl font-bold", range.color)}>{confidence}%</p>
      </div>
      <p className="text-xs text-[var(--mopo-text-secondary)]">Confidence</p>
    </div>
  );
}

export default function BoxOfficeePage() {
  const [searchOpen, setSearchOpen] = useState(false);
  const [searchQuery, setSearchQuery] = useState("");
  const [selectedMovie, setSelectedMovie] = useState<Movie | null>(null);
  const [selectedMarkets, setSelectedMarkets] = useState<string[]>(["US"]);
  const [marketingBudget, setMarketingBudget] = useState(50);
  const [dropdownOpen, setDropdownOpen] = useState(false);
  const queryClient = useQueryClient();

  // Search movies
  const { data: searchData, isLoading: searchLoading, error: searchError } = useQuery({
    queryKey: ["movies-search", searchQuery],
    queryFn: () =>
      api.get<ApiResponse<PagedResponse<Movie>>>(
        "/api/v1/movies/search",
        { params: { q: searchQuery, page: 0, size: 10 } }
      ),
    enabled: searchQuery.length > 2,
  });

  // Predict box office
  const predictMutation = useMutation({
    mutationFn: () =>
      api.post<ApiResponse<unknown>>(
        "/api/v1/box-office-prediction/predict",
        {
          movieId: selectedMovie?.id,
          targetMarkets: selectedMarkets,
          marketingBudget: marketingBudget * 1_000_000,
        }
      ),
  });

  const searchResults = searchData?.data?.items ?? [];
  const prediction = useMemo(
    () =>
      mapApiToBoxOfficePrediction(
        predictMutation.data?.data,
        selectedMovie
      ),
    [predictMutation.data?.data, selectedMovie]
  );

  const toggleMarket = (code: string) => {
    setSelectedMarkets((prev) =>
      prev.includes(code) ? prev.filter((m) => m !== code) : [...prev, code]
    );
  };

  const formatCurrency = (value: number) => {
    return `$${(value / 1_000_000).toFixed(1)}M`;
  };

  return (
    <motion.div
      initial={{ opacity: 0 }}
      animate={{ opacity: 1 }}
      className="space-y-8 pb-12"
    >
      {/* Feature Guide */}
      <FeatureGuide
        featureId="box-office-prediction"
        title="Box Office Prediction"
        description="Predict opening weekend and total box office revenue across global markets. Select your film, target markets, and marketing budget to get AI-powered forecasts with confidence scores and comparable film analysis."
      />

      {/* Header */}
      <div className="mb-8">
        <div className="flex items-center gap-3 mb-2">
          <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-gradient-to-br from-[var(--mopo-primary)]/20 to-[var(--mopo-accent)]/20">
            <Zap className="h-6 w-6 text-[var(--mopo-primary)]" />
          </div>
          <h1 className="text-3xl font-bold text-white">Box Office Prediction</h1>
        </div>
        <p className="text-[var(--mopo-text-secondary)] ml-13">
          AI-powered revenue forecasting for film releases
        </p>
      </div>

      {/* Input Section */}
      <motion.div variants={item}>
        <Card className="border-[var(--mopo-border)] bg-gradient-to-br from-[var(--mopo-primary)]/5 to-[var(--mopo-accent)]/5">
          <CardHeader>
            <CardTitle className="flex items-center gap-2">
              <Film className="h-5 w-5" /> Configure Prediction
            </CardTitle>
          </CardHeader>
          <CardContent className="space-y-6">
            {/* Movie Selector */}
            <div className="space-y-2 relative">
              <label className="text-sm font-medium text-[var(--mopo-text-secondary)]">
                Movie
              </label>
              <div className="relative">
                <Search className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-[var(--mopo-muted)]" />
                <Input
                  type="text"
                  placeholder="Search for a movie..."
                  value={searchQuery}
                  onChange={(e) => setSearchQuery(e.target.value)}
                  className="pl-9"
                  autoFocus={searchOpen}
                />
              </div>

              {/* Search Results — parent must be relative so dropdown positions under Movie field */}
              {searchQuery.length > 2 && (
                <div className="absolute left-0 right-0 top-full z-20 mt-1 rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-navbar-start)] shadow-xl max-h-48 overflow-y-auto">
                  {searchLoading ? (
                    <div className="p-4 text-center text-sm text-[var(--mopo-text-secondary)]">
                      Searching...
                    </div>
                  ) : searchError ? (
                    <div className="p-4 text-center text-sm text-red-400">
                      Failed to search movies. Please check the backend is running on port 8081.
                    </div>
                  ) : searchResults.length === 0 ? (
                    <div className="p-4 text-center text-sm text-[var(--mopo-text-secondary)]">
                      No movies found
                    </div>
                  ) : (
                    searchResults.map((movie) => (
                      <button
                        key={movie.id}
                        onClick={() => {
                          setSelectedMovie(movie);
                          setSearchQuery("");
                        }}
                        className="w-full flex items-center gap-3 px-4 py-3 hover:bg-[var(--mopo-input-bg)] transition-colors border-b border-[var(--mopo-border)] last:border-b-0"
                      >
                        {movie.posterUrl && (
                          <img
                            src={movie.posterUrl}
                            alt={movie.title}
                            className="w-8 h-12 object-cover rounded"
                          />
                        )}
                        <div className="text-left">
                          <p className="text-sm font-medium text-white">{movie.title}</p>
                          {movie.year && (
                            <p className="text-xs text-[var(--mopo-text-secondary)]">
                              {movie.year}
                            </p>
                          )}
                        </div>
                      </button>
                    ))
                  )}
                </div>
              )}

              {/* Selected Movie */}
              {selectedMovie && (
                <div className="p-3 rounded-lg bg-[var(--mopo-input-bg)] border border-[var(--mopo-primary)]/50 flex items-center gap-3">
                  {selectedMovie.posterUrl && (
                    <img
                      src={selectedMovie.posterUrl}
                      alt={selectedMovie.title}
                      className="w-10 h-16 object-cover rounded"
                    />
                  )}
                  <div className="flex-1">
                    <p className="font-semibold text-white">{selectedMovie.title}</p>
                    {selectedMovie.year && (
                      <p className="text-xs text-[var(--mopo-text-secondary)]">
                        {selectedMovie.year}
                      </p>
                    )}
                  </div>
                  <button
                    onClick={() => setSelectedMovie(null)}
                    className="text-[var(--mopo-muted)] hover:text-white"
                  >
                    ×
                  </button>
                </div>
              )}
            </div>

            {/* Markets Multi-select */}
            <div className="space-y-2">
              <label className="text-sm font-medium text-[var(--mopo-text-secondary)]">
                Target Markets
              </label>
              <div className="relative">
                <button
                  onClick={() => setDropdownOpen(!dropdownOpen)}
                  className="w-full flex items-center justify-between px-4 py-2.5 rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] text-[var(--mopo-text-primary)] hover:border-[var(--mopo-primary)] transition-colors"
                >
                  <span className="text-sm">
                    {selectedMarkets.length} market{selectedMarkets.length !== 1 ? "s" : ""} selected
                  </span>
                  <ChevronDown
                    className={cn(
                      "h-4 w-4 transition-transform",
                      dropdownOpen && "rotate-180"
                    )}
                  />
                </button>

                {dropdownOpen && (
                  <div className="absolute z-10 w-full mt-2 rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-navbar-start)] shadow-xl p-3 space-y-2">
                    {MARKETS.map((market) => (
                      <label
                        key={market.code}
                        className="flex items-center gap-2 cursor-pointer hover:bg-[var(--mopo-input-bg)] p-2 rounded transition-colors"
                      >
                        <input
                          type="checkbox"
                          checked={selectedMarkets.includes(market.code)}
                          onChange={() => toggleMarket(market.code)}
                          className="rounded border border-[var(--mopo-border)]"
                        />
                        <span className="text-sm text-[var(--mopo-text-primary)]">
                          {market.label}
                        </span>
                      </label>
                    ))}
                  </div>
                )}
              </div>

              {/* Selected Markets Display */}
              <div className="flex flex-wrap gap-2">
                {selectedMarkets.map((code) => {
                  const market = MARKETS.find((m) => m.code === code);
                  return (
                    <Badge
                      key={code}
                      className="bg-[var(--mopo-primary)]/20 text-[var(--mopo-primary)] border-[var(--mopo-primary)]/30"
                    >
                      {market?.label}
                    </Badge>
                  );
                })}
              </div>
            </div>

            {/* Marketing Budget Slider */}
            <div className="space-y-3">
              <div className="flex items-center justify-between">
                <label className="text-sm font-medium text-[var(--mopo-text-secondary)]">
                  Marketing Budget
                </label>
                <span className="text-lg font-semibold text-[var(--mopo-primary)]">
                  ${marketingBudget}M
                </span>
              </div>
              <input
                type="range"
                min="1"
                max="200"
                value={marketingBudget}
                onChange={(e) => setMarketingBudget(Number(e.target.value))}
                className="w-full h-2 bg-[var(--mopo-border)] rounded-lg appearance-none cursor-pointer accent-[var(--mopo-primary)]"
              />
              <div className="flex justify-between text-xs text-[var(--mopo-text-secondary)]">
                <span>$1M</span>
                <span>$200M</span>
              </div>
            </div>

            {/* Predict Button */}
            <Button
              onClick={() => predictMutation.mutate()}
              disabled={!selectedMovie || selectedMarkets.length === 0 || predictMutation.isPending}
              loading={predictMutation.isPending}
              className="w-full bg-gradient-to-r from-[var(--mopo-primary)] to-[var(--mopo-accent)] hover:from-[var(--mopo-primary)]/80 hover:to-[var(--mopo-accent)]/80 h-11 text-base font-semibold gap-2"
            >
              <Sparkles className="h-4 w-4" />
              Generate Prediction
            </Button>
          </CardContent>
        </Card>
      </motion.div>

      {/* Error Display */}
      {predictMutation.isError && (
        <motion.div variants={item}>
          <Card className="border-red-500/50 bg-red-500/10">
            <CardContent className="pt-6 flex items-start gap-3">
              <AlertCircle className="w-5 h-5 text-red-500 flex-shrink-0 mt-0.5" />
              <div>
                <p className="font-medium text-red-700">Prediction Error</p>
                <p className="text-sm text-red-600">
                  {predictMutation.error instanceof Error ? predictMutation.error.message : 'Something went wrong. Please check the backend is running on port 8081'}
                </p>
              </div>
            </CardContent>
          </Card>
        </motion.div>
      )}

      {/* Prediction Results */}
      {prediction && (
        <motion.div
          variants={container}
          initial="hidden"
          animate="show"
          className="space-y-8"
        >
          {/* Big Numbers */}
          <motion.div
            variants={item}
            className="grid grid-cols-1 md:grid-cols-3 gap-6"
          >
            <Card className="border-[var(--mopo-border)]">
              <CardContent className="pt-6 text-center space-y-2">
                <p className="text-sm text-[var(--mopo-text-secondary)]">Opening Weekend</p>
                <p className="text-3xl font-bold text-[var(--mopo-primary)]">
                  {formatCurrency(prediction.openingWeekend)}
                </p>
              </CardContent>
            </Card>

            <Card className="border-[var(--mopo-border)]">
              <CardContent className="pt-6 text-center space-y-2">
                <p className="text-sm text-[var(--mopo-text-secondary)]">Domestic Total</p>
                <p className="text-3xl font-bold text-[var(--mopo-accent)]">
                  {formatCurrency(prediction.domesticTotal)}
                </p>
              </CardContent>
            </Card>

            <Card className="border-[var(--mopo-border)]">
              <CardContent className="pt-6 text-center space-y-2">
                <p className="text-sm text-[var(--mopo-text-secondary)]">Worldwide Total</p>
                <p className="text-3xl font-bold text-white">
                  {formatCurrency(prediction.worldwideTotal)}
                </p>
              </CardContent>
            </Card>
          </motion.div>

          {/* Confidence Gauge & Comparable Films */}
          <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
            {/* Confidence */}
            <motion.div variants={item}>
              <Card className="border-[var(--mopo-border)] h-full">
                <CardHeader>
                  <CardTitle className="flex items-center gap-2">
                    <Star className="h-5 w-5 text-[var(--mopo-accent)]" />
                    Prediction Confidence
                  </CardTitle>
                </CardHeader>
                <CardContent className="flex items-center justify-center py-8">
                  <ConfidenceGauge confidence={prediction.confidence} />
                </CardContent>
              </Card>
            </motion.div>

            {/* Comparable Films */}
            <motion.div variants={item}>
              <Card className="border-[var(--mopo-border)]">
                <CardHeader>
                  <CardTitle className="flex items-center gap-2">
                    <Film className="h-5 w-5 text-[var(--mopo-primary)]" />
                    Comparable Films
                  </CardTitle>
                </CardHeader>
                <CardContent className="space-y-3">
                  {prediction.comparableFilms.slice(0, 3).map((film, idx) => (
                    <motion.div
                      key={film.title}
                      variants={item}
                      className="p-3 rounded-lg bg-[var(--mopo-input-bg)] border border-[var(--mopo-border)] hover:border-[var(--mopo-primary)]/50 transition-colors"
                    >
                      <div className="flex items-start gap-3">
                        {film.posterUrl && (
                          <img
                            src={film.posterUrl}
                            alt={film.title}
                            className="w-10 h-16 object-cover rounded flex-shrink-0"
                          />
                        )}
                        <div className="flex-1 min-w-0">
                          <p className="font-semibold text-white text-sm truncate">
                            {film.title}
                          </p>
                          <p className="text-xs text-[var(--mopo-text-secondary)]">
                            {film.year} • {formatCurrency(film.actualBoxOffice)}
                          </p>
                          <Badge className="mt-1 bg-[var(--mopo-primary)]/20 text-[var(--mopo-primary)]">
                            {(film.similarity * 100).toFixed(0)}% similar
                          </Badge>
                        </div>
                      </div>
                    </motion.div>
                  ))}
                </CardContent>
              </Card>
            </motion.div>
          </div>

          {/* Risk Factors & Strengths */}
          <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
            {/* Risk Factors */}
            <motion.div variants={item}>
              <Card className="border-[var(--mopo-border)]">
                <CardHeader>
                  <CardTitle className="flex items-center gap-2">
                    <AlertCircle className="h-5 w-5 text-red-400" />
                    Risk Factors
                  </CardTitle>
                </CardHeader>
                <CardContent className="space-y-2">
                  {prediction.riskFactors.map((risk, idx) => (
                    <motion.div
                      key={idx}
                      variants={item}
                      className="flex items-center gap-2 p-2 rounded-lg bg-red-500/5 border border-red-500/20"
                    >
                      <div
                        className={cn(
                          "w-2 h-2 rounded-full flex-shrink-0",
                          risk.severity === "high" && "bg-red-500",
                          risk.severity === "medium" && "bg-orange-500",
                          risk.severity === "low" && "bg-yellow-500"
                        )}
                      />
                      <span className="text-xs text-white">{risk.factor}</span>
                    </motion.div>
                  ))}
                </CardContent>
              </Card>
            </motion.div>

            {/* Strengths */}
            <motion.div variants={item}>
              <Card className="border-[var(--mopo-border)]">
                <CardHeader>
                  <CardTitle className="flex items-center gap-2">
                    <Check className="h-5 w-5 text-green-400" />
                    Strengths
                  </CardTitle>
                </CardHeader>
                <CardContent className="space-y-2">
                  {prediction.strengths.map((strength, idx) => (
                    <motion.div
                      key={idx}
                      variants={item}
                      className="flex items-center justify-between p-2 rounded-lg bg-green-500/5 border border-green-500/20"
                    >
                      <span className="text-xs text-white">{strength.strength}</span>
                      <span className="text-xs font-semibold text-green-400">
                        +{strength.confidence}%
                      </span>
                    </motion.div>
                  ))}
                </CardContent>
              </Card>
            </motion.div>
          </div>

          {/* Market Breakdown Table */}
          <motion.div variants={item}>
            <Card className="border-[var(--mopo-border)]">
              <CardHeader>
                <CardTitle className="flex items-center gap-2">
                  <MapPin className="h-5 w-5 text-[var(--mopo-primary)]" />
                  Market Breakdown
                </CardTitle>
              </CardHeader>
              <CardContent>
                <div className="overflow-x-auto">
                  <table className="w-full text-sm">
                    <thead>
                      <tr className="border-b border-[var(--mopo-border)]">
                        <th className="text-left py-3 px-3 font-semibold text-[var(--mopo-text-secondary)]">
                          Territory
                        </th>
                        <th className="text-right py-3 px-3 font-semibold text-[var(--mopo-text-secondary)]">
                          Predicted Gross
                        </th>
                        <th className="text-right py-3 px-3 font-semibold text-[var(--mopo-text-secondary)]">
                          % of Worldwide
                        </th>
                      </tr>
                    </thead>
                    <tbody>
                      {prediction.marketBreakdown.map((market, idx) => (
                        <tr
                          key={market.territory}
                          className={cn(
                            idx % 2 === 0 && "bg-[var(--mopo-input-bg)]/30",
                            "border-b border-[var(--mopo-border)] hover:bg-[var(--mopo-input-bg)]/50 transition-colors"
                          )}
                        >
                          <td className="py-3 px-3 text-white">{market.territory}</td>
                          <td className="py-3 px-3 text-right text-[var(--mopo-accent)]">
                            {formatCurrency(market.predictedGross)}
                          </td>
                          <td className="py-3 px-3 text-right">
                            <div className="flex items-center justify-end gap-2">
                              <div className="w-16 h-2 rounded-full bg-[var(--mopo-border)]">
                                <motion.div
                                  className="h-full bg-gradient-to-r from-[var(--mopo-primary)] to-[var(--mopo-accent)] rounded-full"
                                  initial={{ width: 0 }}
                                  animate={{ width: `${market.percentageOfWorldwide}%` }}
                                  transition={{ delay: idx * 0.05 }}
                                />
                              </div>
                              <span className="text-xs font-semibold w-8 text-right">
                                {market.percentageOfWorldwide.toFixed(1)}%
                              </span>
                            </div>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </CardContent>
            </Card>
          </motion.div>
        </motion.div>
      )}
    </motion.div>
  );
}
