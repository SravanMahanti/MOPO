"use client";

import { useState, useEffect } from "react";
import { Activity, Search, TrendingUp, Shield, Users, Film, ChevronRight, AlertTriangle, CheckCircle } from "lucide-react";
import { FeatureGuide } from "@/components/feature-guide";
import { api } from "@/lib/api";

interface HealthBreakdown {
  score: number;
  maxScore: number;
  label: string;
  description: string;
}

interface HealthScore {
  movieId: number;
  movieTitle: string;
  posterUrl: string;
  healthScore: number;
  grade: string;
  status: string;
  breakdown: Record<string, HealthBreakdown>;
  recommendations: string[];
  calculatedAt: string;
}

interface Movie {
  id: number;
  title: string;
  posterUrl?: string;
}

export default function FilmHealthScorePage() {
  const [movies, setMovies] = useState<Movie[]>([]);
  const [selectedMovieId, setSelectedMovieId] = useState<number | null>(null);
  const [healthData, setHealthData] = useState<HealthScore | null>(null);
  const [loading, setLoading] = useState(false);
  const [searchQuery, setSearchQuery] = useState("");

  useEffect(() => {
    api.get<{ data: Movie[] }>("/api/v1/analytics/movies/search?q=")
      .then((res) => setMovies(res.data || []))
      .catch(() => {});
  }, []);

  const analyzeFilm = async (movieId: number) => {
    setSelectedMovieId(movieId);
    setLoading(true);
    try {
      const res = await api.get<{ data: HealthScore }>(`/api/v1/film-health/${movieId}`);
      setHealthData(res.data);
    } catch (err) {
      console.error("Failed to fetch health score:", err);
    } finally {
      setLoading(false);
    }
  };

  const getScoreColor = (score: number) => {
    if (score >= 75) return "text-green-600";
    if (score >= 55) return "text-yellow-600";
    if (score >= 40) return "text-orange-500";
    return "text-red-500";
  };

  const getGradientColor = (score: number) => {
    if (score >= 75) return "from-green-500 to-emerald-600";
    if (score >= 55) return "from-yellow-500 to-amber-600";
    if (score >= 40) return "from-orange-500 to-orange-600";
    return "from-red-500 to-red-600";
  };

  const getBarColor = (score: number, max: number) => {
    const pct = (score / max) * 100;
    if (pct >= 75) return "bg-green-500";
    if (pct >= 50) return "bg-yellow-500";
    if (pct >= 25) return "bg-orange-500";
    return "bg-red-500";
  };

  const breakdownIcons: Record<string, React.ReactNode> = {
    audienceBuzz: <Users className="h-5 w-5" />,
    piracyHealth: <Shield className="h-5 w-5" />,
    boxOfficeTrajectory: <TrendingUp className="h-5 w-5" />,
    contentStrength: <Film className="h-5 w-5" />,
  };

  const filteredMovies = movies.filter(m =>
    m.title.toLowerCase().includes(searchQuery.toLowerCase())
  );

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold text-[var(--mopo-text-primary)]">Film Health Score</h1>
        <p className="text-[var(--mopo-muted)] mt-1">One number that tells you how your film is doing — combining audience buzz, piracy risk, box office trajectory, and content strength.</p>
      </div>

      <FeatureGuide
        featureId="film-health-score"
        title="How Film Health Score Works"
        description="Select any film to get a composite 0-100 health score. The score combines four dimensions: audience engagement, piracy protection status, revenue health, and content completeness. Use it to quickly identify which films need attention."
      />

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        {/* Movie selector */}
        <div className="lg:col-span-1 space-y-4">
          <div className="rounded-xl border border-[var(--mopo-border)] bg-[var(--mopo-card-bg)] p-4">
            <h2 className="text-sm font-semibold text-[var(--mopo-text-primary)] mb-3">Select a Film</h2>
            <div className="relative mb-3">
              <Search className="absolute left-3 top-1/2 -translate-y-1/2 h-4 w-4 text-[var(--mopo-muted)]" />
              <input
                type="text"
                placeholder="Search films..."
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.target.value)}
                className="w-full rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] pl-9 pr-3 py-2 text-sm text-[var(--mopo-text-primary)] placeholder:text-[var(--mopo-muted)] focus:border-[var(--mopo-primary)] focus:outline-none"
              />
            </div>
            <div className="space-y-1 max-h-[500px] overflow-y-auto">
              {filteredMovies.length === 0 ? (
                <p className="text-sm text-[var(--mopo-muted)] py-4 text-center">No movies found. Import from TMDB first.</p>
              ) : (
                filteredMovies.slice(0, 20).map((movie) => (
                  <button
                    key={movie.id}
                    onClick={() => analyzeFilm(movie.id)}
                    className={`w-full flex items-center gap-3 rounded-lg px-3 py-2.5 text-left transition-colors ${
                      selectedMovieId === movie.id
                        ? "bg-[var(--mopo-primary)]/10 border border-[var(--mopo-primary)]/30"
                        : "hover:bg-[var(--mopo-primary)]/5"
                    }`}
                  >
                    <Film className="h-4 w-4 text-[var(--mopo-muted)] shrink-0" />
                    <span className="text-sm font-medium text-[var(--mopo-text-primary)] truncate">{movie.title}</span>
                    <ChevronRight className="h-4 w-4 text-[var(--mopo-muted)] ml-auto shrink-0" />
                  </button>
                ))
              )}
            </div>
          </div>
        </div>

        {/* Health score display */}
        <div className="lg:col-span-2 space-y-4">
          {loading ? (
            <div className="rounded-xl border border-[var(--mopo-border)] bg-[var(--mopo-card-bg)] p-12 text-center">
              <div className="animate-spin h-8 w-8 border-2 border-[var(--mopo-primary)] border-t-transparent rounded-full mx-auto mb-3"></div>
              <p className="text-[var(--mopo-muted)]">Calculating health score...</p>
            </div>
          ) : healthData ? (
            <>
              {/* Main score card */}
              <div className="rounded-xl border border-[var(--mopo-border)] bg-[var(--mopo-card-bg)] p-6">
                <div className="flex items-center gap-6">
                  <div className={`flex items-center justify-center h-24 w-24 rounded-2xl bg-gradient-to-br ${getGradientColor(healthData.healthScore)} text-white shrink-0`}>
                    <div className="text-center">
                      <div className="text-3xl font-bold">{healthData.healthScore}</div>
                      <div className="text-xs opacity-80">{healthData.grade}</div>
                    </div>
                  </div>
                  <div>
                    <h2 className="text-xl font-bold text-[var(--mopo-text-primary)]">{healthData.movieTitle}</h2>
                    <p className={`text-lg font-semibold ${getScoreColor(healthData.healthScore)}`}>{healthData.status}</p>
                    <p className="text-sm text-[var(--mopo-muted)] mt-1">Calculated on {healthData.calculatedAt}</p>
                  </div>
                </div>
              </div>

              {/* Breakdown */}
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                {Object.entries(healthData.breakdown).map(([key, data]) => (
                  <div key={key} className="rounded-xl border border-[var(--mopo-border)] bg-[var(--mopo-card-bg)] p-4">
                    <div className="flex items-center gap-2 mb-2">
                      <span className="text-[var(--mopo-primary)]">{breakdownIcons[key]}</span>
                      <span className="text-sm font-semibold text-[var(--mopo-text-primary)]">{data.label}</span>
                      <span className="ml-auto text-sm font-bold text-[var(--mopo-text-primary)]">{data.score}/{data.maxScore}</span>
                    </div>
                    <div className="w-full h-2 bg-[var(--mopo-border)] rounded-full overflow-hidden mb-2">
                      <div
                        className={`h-full rounded-full transition-all ${getBarColor(data.score, data.maxScore)}`}
                        style={{ width: `${(data.score / data.maxScore) * 100}%` }}
                      />
                    </div>
                    <p className="text-xs text-[var(--mopo-muted)]">{data.description}</p>
                  </div>
                ))}
              </div>

              {/* Recommendations */}
              <div className="rounded-xl border border-[var(--mopo-border)] bg-[var(--mopo-card-bg)] p-4">
                <h3 className="text-sm font-semibold text-[var(--mopo-text-primary)] mb-3">Recommendations</h3>
                <div className="space-y-2">
                  {healthData.recommendations.map((rec, i) => (
                    <div key={i} className="flex items-start gap-2">
                      {healthData.healthScore >= 65 ? (
                        <CheckCircle className="h-4 w-4 text-green-500 shrink-0 mt-0.5" />
                      ) : (
                        <AlertTriangle className="h-4 w-4 text-amber-500 shrink-0 mt-0.5" />
                      )}
                      <span className="text-sm text-[var(--mopo-text-secondary)]">{rec}</span>
                    </div>
                  ))}
                </div>
              </div>
            </>
          ) : (
            <div className="rounded-xl border border-[var(--mopo-border)] bg-[var(--mopo-card-bg)] p-12 text-center">
              <Activity className="h-12 w-12 text-[var(--mopo-muted)] mx-auto mb-3" />
              <h3 className="text-lg font-semibold text-[var(--mopo-text-primary)]">Select a film to analyze</h3>
              <p className="text-sm text-[var(--mopo-muted)] mt-1">Choose any film from the list to see its composite health score</p>
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
