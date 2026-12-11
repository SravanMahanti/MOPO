"use client";

/**
 * Studio Buzz dashboard (/b2b/buzz).
 *
 * YouTube-first talk measurement for one tracked film at a time: sentiment
 * with n + 95% CI, aspect heatmap, velocity, topics, alerts, daily brief,
 * GDELT news, and curated X "Producer picks". Every panel loads and fails
 * independently and shows an honest empty/disabled/error state — no panel
 * ever renders sample numbers as if they were real.
 */

import { useCallback, useEffect, useRef, useState } from "react";
import { Activity } from "lucide-react";
import {
  addTrackedMovie,
  getAlerts,
  getBuzzSummary,
  getDailyBrief,
  getNews,
  listEmbeds,
  listTrackedMovies,
  triggerIngest,
  type BuzzAlert,
  type BuzzSummary,
  type CuratedEmbed,
  type DailyBrief,
  type IngestStatus,
  type NewTrackedMovie,
  type NewsItem,
  type TrackedMovie,
} from "@/lib/buzz-api";
import { AspectHeatmap } from "@/components/buzz/aspect-heatmap";
import { DailyBriefCard, NewsStrip } from "@/components/buzz/brief-news";
import {
  PanelBody,
  PanelEmpty,
  PanelError,
  PanelLoading,
  fmtWhen,
  type PanelState,
} from "@/components/buzz/buzz-ui";
import {
  AddMovieForm,
  IngestControls,
  MovieSelector,
  PhaseIndicator,
} from "@/components/buzz/movie-controls";
import { SentimentPanel } from "@/components/buzz/sentiment-panel";
import { AlertsList, TopicsList } from "@/components/buzz/topics-alerts";
import { VelocityChart } from "@/components/buzz/velocity-chart";
import { XEmbeds } from "@/components/buzz/x-embeds";

const UNKNOWN_INGEST: IngestStatus = {
  enabled: null,
  reason: null,
  quotaUsedToday: null,
  quotaLimitToday: null,
  lastRunAt: null,
};

const errMsg = (err: unknown, fallback: string) =>
  err instanceof Error && err.message ? err.message : fallback;

export default function BuzzPage() {
  const [movies, setMovies] = useState<PanelState<TrackedMovie[]>>({ status: "loading" });
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [adding, setAdding] = useState(false);
  const [addError, setAddError] = useState<string | null>(null);

  const [summary, setSummary] = useState<PanelState<BuzzSummary>>({ status: "loading" });
  const [brief, setBrief] = useState<PanelState<DailyBrief | null>>({ status: "loading" });
  const [alerts, setAlerts] = useState<PanelState<BuzzAlert[]>>({ status: "loading" });
  const [news, setNews] = useState<PanelState<NewsItem[]>>({ status: "loading" });
  const [embeds, setEmbeds] = useState<PanelState<CuratedEmbed[]>>({ status: "loading" });

  const [ingestRunning, setIngestRunning] = useState(false);
  const [ingestMessage, setIngestMessage] = useState<string | null>(null);
  const [ingestOverride, setIngestOverride] = useState<IngestStatus | null>(null);

  // Guards against a slow response for movie A landing after switching to B.
  const requestSeq = useRef(0);

  const loadMovies = useCallback(async () => {
    setMovies({ status: "loading" });
    try {
      const list = await listTrackedMovies();
      setMovies({ status: "ready", data: list });
      setSelectedId((prev) =>
        prev && list.some((m) => m.id === prev) ? prev : (list[0]?.id ?? null)
      );
    } catch (err) {
      setMovies({
        status: "error",
        message: errMsg(err, "Could not load tracked movies."),
      });
    }
  }, []);

  useEffect(() => {
    void loadMovies();
  }, [loadMovies]);

  const loadPanels = useCallback(async (movieId: string) => {
    const seq = ++requestSeq.current;
    const fresh = () => requestSeq.current === seq;
    setSummary({ status: "loading" });
    setBrief({ status: "loading" });
    setAlerts({ status: "loading" });
    setNews({ status: "loading" });
    setEmbeds({ status: "loading" });
    setIngestOverride(null);

    const [summaryR, briefR, alertsR, newsR, embedsR] = await Promise.allSettled([
      getBuzzSummary(movieId),
      getDailyBrief(movieId),
      getAlerts(movieId),
      getNews(movieId),
      listEmbeds(movieId),
    ]);
    if (!fresh()) return;

    const summaryData = summaryR.status === "fulfilled" ? summaryR.value : null;
    setSummary(
      summaryData
        ? { status: "ready", data: summaryData }
        : {
            status: "error",
            message: errMsg(
              summaryR.status === "rejected" ? summaryR.reason : null,
              "Could not load the buzz summary."
            ),
          }
    );
    // Brief/alerts/news: prefer their own endpoints, fall back to copies
    // folded into the summary payload when the backend provides them there.
    setBrief(
      briefR.status === "fulfilled"
        ? { status: "ready", data: briefR.value ?? summaryData?.brief ?? null }
        : summaryData?.brief !== null && summaryData?.brief !== undefined
          ? { status: "ready", data: summaryData.brief }
          : {
              status: "error",
              message: errMsg(briefR.reason, "Could not load the daily brief."),
            }
    );
    setAlerts(
      alertsR.status === "fulfilled"
        ? { status: "ready", data: alertsR.value }
        : summaryData?.alerts
          ? { status: "ready", data: summaryData.alerts }
          : {
              status: "error",
              message: errMsg(alertsR.reason, "Could not load alerts."),
            }
    );
    setNews(
      newsR.status === "fulfilled"
        ? { status: "ready", data: newsR.value }
        : summaryData?.news
          ? { status: "ready", data: summaryData.news }
          : {
              status: "error",
              message: errMsg(newsR.reason, "Could not load news mentions."),
            }
    );
    setEmbeds(
      embedsR.status === "fulfilled"
        ? { status: "ready", data: embedsR.value }
        : {
            status: "error",
            message: errMsg(embedsR.reason, "Could not load producer picks."),
          }
    );
  }, []);

  useEffect(() => {
    if (selectedId) {
      setIngestMessage(null);
      void loadPanels(selectedId);
    }
  }, [selectedId, loadPanels]);

  const selected =
    movies.status === "ready"
      ? (movies.data.find((m) => m.id === selectedId) ?? null)
      : null;

  async function handleAddMovie(input: NewTrackedMovie): Promise<boolean> {
    setAdding(true);
    setAddError(null);
    try {
      const created = await addTrackedMovie(input);
      setMovies((prev) =>
        prev.status === "ready"
          ? { status: "ready", data: [...prev.data, created] }
          : { status: "ready", data: [created] }
      );
      setSelectedId(created.id);
      return true;
    } catch (err) {
      setAddError(errMsg(err, "Could not start tracking that movie."));
      return false;
    } finally {
      setAdding(false);
    }
  }

  async function handleIngest() {
    if (!selected) return;
    setIngestRunning(true);
    setIngestMessage(null);
    try {
      const result = await triggerIngest(selected.id);
      setIngestOverride(result.ingest);
      setIngestMessage(
        result.message ??
          (result.accepted
            ? "Ingest started. Fresh numbers appear here once it finishes — refresh in a few minutes."
            : "Ingest was not accepted by the server.")
      );
      if (result.accepted) void loadPanels(selected.id);
    } catch (err) {
      setIngestMessage(errMsg(err, "Ingest failed. Try again later."));
    } finally {
      setIngestRunning(false);
    }
  }

  const ingestStatus: IngestStatus =
    ingestOverride ??
    (summary.status === "ready" ? summary.data.ingest : UNKNOWN_INGEST);
  const updatedAt =
    summary.status === "ready" ? fmtWhen(summary.data.updatedAt) : null;
  const retry = () => {
    if (selectedId) void loadPanels(selectedId);
  };

  return (
    <div className="min-w-0 space-y-5">
      <header className="space-y-2">
        <h1 className="flex items-center gap-2 text-2xl font-extrabold text-[var(--mopo-text-primary)] sm:text-3xl">
          <Activity className="h-7 w-7 shrink-0 text-[var(--mopo-primary)]" aria-hidden />
          Studio Buzz
        </h1>
        <p className="max-w-3xl text-sm text-[var(--mopo-text-secondary)]">
          What audiences are actually saying about your film — YouTube comment
          sentiment with sample sizes and confidence intervals, aspect by
          aspect, plus news mentions and your own curated X picks. Sources are
          kept separate and labelled; nothing here is estimated silently.
        </p>
      </header>

      {movies.status === "loading" && <PanelLoading label="Loading tracked movies…" />}
      {movies.status === "error" && (
        <PanelError message={movies.message} onRetry={() => void loadMovies()} />
      )}

      {movies.status === "ready" && (
        <>
          <div className="flex flex-wrap items-start gap-3">
            <MovieSelector
              movies={movies.data}
              selectedId={selectedId}
              onSelect={setSelectedId}
            />
            <AddMovieForm onAdd={handleAddMovie} adding={adding} error={addError} />
          </div>

          {!selected ? (
            <PanelEmpty
              title="No movies tracked yet"
              detail="Track your first film above. Buzz tracking samples YouTube videos and comments about it — pre-release, release week, and after."
            />
          ) : (
            <>
              <section className="min-w-0 space-y-3 rounded-[var(--radius-lg)] border border-[var(--mopo-border)] bg-black/30 p-4">
                <div className="flex flex-wrap items-baseline gap-x-3 gap-y-1">
                  <h2 className="min-w-0 break-words text-xl font-extrabold text-[var(--mopo-text-primary)]">
                    {selected.title}
                    {selected.teluguTitle && (
                      <span className="ml-2 text-base font-semibold text-[var(--mopo-accent)]">
                        {selected.teluguTitle}
                      </span>
                    )}
                  </h2>
                  {selected.hero && (
                    <span className="text-sm text-[var(--mopo-text-secondary)]">
                      starring {selected.hero}
                    </span>
                  )}
                  {updatedAt && (
                    <span className="text-xs text-[var(--mopo-text-secondary)]">
                      Updated {updatedAt}
                    </span>
                  )}
                </div>
                <PhaseIndicator movie={selected} />
                <IngestControls
                  ingest={ingestStatus}
                  running={ingestRunning}
                  resultMessage={ingestMessage}
                  onIngest={() => void handleIngest()}
                />
              </section>

              <div className="grid grid-cols-1 gap-5 lg:grid-cols-2">
                {summary.status !== "ready" ? (
                  <div className="lg:col-span-2">
                    <PanelBody state={summary} onRetry={retry}>
                      {() => null}
                    </PanelBody>
                  </div>
                ) : (
                  <>
                    <SentimentPanel sentiment={summary.data.sentiment} />
                    <VelocityChart velocity={summary.data.velocity} />
                    <AspectHeatmap aspects={summary.data.aspects} />
                    <TopicsList topics={summary.data.topics} />
                  </>
                )}
                <PanelBody state={brief} onRetry={retry}>
                  {(b) => <DailyBriefCard brief={b} />}
                </PanelBody>
                <PanelBody state={alerts} onRetry={retry}>
                  {(a) => <AlertsList alerts={a} />}
                </PanelBody>
              </div>

              <PanelBody state={news} onRetry={retry}>
                {(n) => <NewsStrip news={n} />}
              </PanelBody>

              <PanelBody state={embeds} onRetry={retry}>
                {(list) => (
                  <XEmbeds
                    movieId={selected.id}
                    embeds={list}
                    onChange={(next) => setEmbeds({ status: "ready", data: next })}
                  />
                )}
              </PanelBody>
            </>
          )}
        </>
      )}
    </div>
  );
}
