"use client";

import { useCallback, useEffect, useMemo, useState } from "react";
import Link from "next/link";
import {
  fetchOttReleases,
  formatOttDate,
  formatRuntime,
  formatWeekRange,
  type OttPlatformGroup,
  type OttReleaseEntry,
  type OttReleasesResponse,
} from "@/lib/ott-releases";

/** Brand-ish colors per platform; unknown platforms fall back to grey. */
const PLATFORM_COLORS: Record<string, string> = {
  Netflix: "#E50914",
  "Prime Video": "#00A8E1",
  ZEE5: "#8230C6",
  SonyLIV: "#1CC749",
  aha: "#FF6B00",
  "Sun NXT": "#F5C518",
  "ETV Win": "#E23744",
  JioHotstar: "#1F80E0",
};

function platformColor(platform: string): string {
  return PLATFORM_COLORS[platform] ?? "#6B7280";
}

function OriginBadge({ origin }: { origin: string }) {
  const dubbed = origin === "DUBBED";
  return (
    <span
      className={`inline-flex items-center rounded-full px-2 py-0.5 text-[10px] font-semibold uppercase tracking-wide ${
        dubbed ? "bg-amber-500/20 text-amber-300" : "bg-emerald-500/20 text-emerald-300"
      }`}
    >
      {dubbed ? "Telugu dubbed" : "Telugu original"}
    </span>
  );
}

function OttCard({ entry }: { entry: OttReleaseEntry }) {
  const body = (
    <>
      <div className="relative aspect-[2/3] w-20 shrink-0 overflow-hidden bg-neutral-800 sm:w-24">
        {entry.posterUrl ? (
          // eslint-disable-next-line @next/next/no-img-element
          <img
            src={entry.posterUrl}
            alt={entry.title}
            loading="lazy"
            className="h-full w-full object-cover"
          />
        ) : (
          <div className="flex h-full w-full flex-col items-center justify-center gap-1 bg-neutral-800 px-2 text-center">
            <span className="text-2xl">🎬</span>
            <span className="line-clamp-3 text-xs font-medium text-neutral-300">{entry.title}</span>
          </div>
        )}
      </div>
      <div className="flex min-w-0 flex-1 flex-col gap-1 p-3">
        <h3 className="line-clamp-2 text-sm font-semibold leading-snug text-white">{entry.title}</h3>
        <p className="text-xs text-neutral-400">
          {formatOttDate(entry.ottReleaseDate)}
          {entry.genre ? ` · ${entry.genre}` : ""}
          {formatRuntime(entry.runtimeMinutes) ? ` · ${formatRuntime(entry.runtimeMinutes)}` : ""}
        </p>
        <div className="mt-auto flex flex-wrap items-center gap-2 pt-1">
          <OriginBadge origin={entry.origin} />
          {entry.tmdbRating ? (
            <span className="text-xs text-amber-400">★ {entry.tmdbRating.toFixed(1)}</span>
          ) : null}
        </div>
      </div>
    </>
  );

  const cardClass =
    "flex overflow-hidden rounded-xl border border-neutral-800 bg-neutral-900/60 transition hover:border-neutral-600";
  // Entries matched to a movie link to its detail page; unmatched titles
  // are plain cards (no dead link).
  return entry.movieId ? (
    <Link href={`/b2c/movies/${entry.movieId}`} className={cardClass}>
      {body}
    </Link>
  ) : (
    <article className={cardClass}>{body}</article>
  );
}

function PlatformSection({ group }: { group: OttPlatformGroup }) {
  const color = platformColor(group.platform);
  return (
    <section aria-label={`${group.platform} releases`} className="mt-8">
      <div className="mb-3 flex items-center gap-3">
        <span className="h-6 w-1.5 rounded-full" style={{ backgroundColor: color }} aria-hidden />
        <h2 className="text-lg font-bold text-white">{group.platform}</h2>
        <span className="rounded-full bg-neutral-800 px-2 py-0.5 text-xs text-neutral-300">
          {group.titles.length} {group.titles.length === 1 ? "title" : "titles"}
        </span>
      </div>
      <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-4">
        {group.titles.map((entry) => (
          <OttCard key={`${entry.platform}-${entry.title}`} entry={entry} />
        ))}
      </div>
    </section>
  );
}

export function OttReleasesPageClient({
  initialData,
  initialError,
}: {
  initialData: OttReleasesResponse | null;
  initialError: string | null;
}) {
  const [data, setData] = useState<OttReleasesResponse | null>(initialData);
  const [error, setError] = useState<string | null>(initialError);
  const [loading, setLoading] = useState(false);
  const [autoRetries, setAutoRetries] = useState(0);
  const [platformFilter, setPlatformFilter] = useState<string>("All");
  const [originFilter, setOriginFilter] = useState<string>("All");

  const retry = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setData(await fetchOttReleases());
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not load this week's OTT releases.");
    } finally {
      setLoading(false);
    }
  }, []);

  // Round 4: the free backend sleeps when idle and takes 2–4 min to wake,
  // so the first load usually fails. Retrying automatically (30s, 60s,
  // 120s — spanning a cold start) recovers without the visitor having to
  // hammer "Try again", and the page never sits on a baked-in error.
  // After the automatic retries give up, the manual button stays.
  const AUTO_RETRY_DELAYS_MS = [30_000, 60_000, 120_000];
  useEffect(() => {
    if (data || !error || autoRetries >= AUTO_RETRY_DELAYS_MS.length) return;
    const delay = AUTO_RETRY_DELAYS_MS[autoRetries];
    const timer = setTimeout(() => {
      setAutoRetries((n) => n + 1);
      void retry();
    }, delay);
    return () => clearTimeout(timer);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [data, error, autoRetries, retry]);

  const platforms = useMemo(() => {
    if (!data) return [];
    const seen = new Set<string>();
    // Defensive ?? []: a malformed payload must render an empty filter
    // bar, never throw (the missing ApiResponse unwrap did exactly that).
    for (const group of [...(data.thisWeek ?? []), ...(data.stillNew ?? []), ...(data.comingSoon ?? [])]) {
      seen.add(group.platform);
    }
    return ["All", ...Array.from(seen)];
  }, [data]);

  const filtered = useMemo(() => {
    if (!data) return null;
    const apply = (groups: OttPlatformGroup[]): OttPlatformGroup[] =>
      groups
        .filter((g) => platformFilter === "All" || g.platform === platformFilter)
        .map((g) => ({
          ...g,
          titles: g.titles.filter((t) => originFilter === "All" || t.origin === originFilter),
        }))
        .filter((g) => g.titles.length > 0);
    return {
      thisWeek: apply(data.thisWeek ?? []),
      stillNew: apply(data.stillNew ?? []),
      comingSoon: apply(data.comingSoon ?? []),
    };
  }, [data, platformFilter, originFilter]);

  if (!data) {
    const autoRetrying = autoRetries < AUTO_RETRY_DELAYS_MS.length;
    return (
      <div className="flex flex-col items-center gap-4 py-20 text-center">
        <p className="text-lg font-semibold">Couldn&apos;t load this week&apos;s OTT releases</p>
        <p className="max-w-md text-sm text-neutral-400">
          {error ?? "The movie service may be waking up — it can take a minute on the free plan."}
        </p>
        {autoRetrying && (
          <p className="text-sm text-neutral-300" role="status">
            {loading ? "Retrying…" : "Waking up the movie service — retrying automatically…"}
          </p>
        )}
        <button
          type="button"
          onClick={retry}
          disabled={loading}
          className="rounded-full bg-[#E50914] px-5 py-2 text-sm font-semibold text-white disabled:opacity-50"
        >
          {loading ? "Retrying…" : "Try again"}
        </button>
      </div>
    );
  }

  const hasThisWeek = (filtered?.thisWeek.length ?? 0) > 0;
  const hasStillNew = (filtered?.stillNew.length ?? 0) > 0;
  const hasComingSoon = (filtered?.comingSoon.length ?? 0) > 0;
  const nothingMatches = !hasThisWeek && !hasStillNew && !hasComingSoon;

  return (
    <div>
      {/* Header: count + week */}
      <header>
        <p className="text-xs font-semibold uppercase tracking-[0.2em] text-[#E8B84B]">OTT Releases</p>
        <h1 className="mt-2 text-3xl font-bold leading-tight sm:text-4xl">
          {data.totalThisWeek} {data.totalThisWeek === 1 ? "title" : "titles"} streaming this week
        </h1>
        <p className="mt-2 text-sm text-neutral-400">
          Week of {formatWeekRange(data.weekStart, data.weekEnd)} · Telugu originals and Telugu-dubbed films
        </p>
      </header>

      {/* Filter chips */}
      <div className="mt-6 flex flex-wrap gap-2" role="group" aria-label="Filter releases">
        {platforms.map((platform) => (
          <button
            key={platform}
            type="button"
            onClick={() => setPlatformFilter(platform)}
            aria-pressed={platformFilter === platform}
            className={`rounded-full px-3 py-1.5 text-sm font-medium transition ${
              platformFilter === platform
                ? "bg-[#E50914] text-white"
                : "bg-neutral-800 text-neutral-300 hover:bg-neutral-700"
            }`}
          >
            {platform}
          </button>
        ))}
        <span className="mx-1 hidden h-8 w-px bg-neutral-800 sm:block" aria-hidden />
        {(["All", "ORIGINAL", "DUBBED"] as const).map((origin) => (
          <button
            key={origin}
            type="button"
            onClick={() => setOriginFilter(origin)}
            aria-pressed={originFilter === origin}
            className={`rounded-full px-3 py-1.5 text-sm font-medium transition ${
              originFilter === origin
                ? "bg-white text-black"
                : "bg-neutral-800 text-neutral-300 hover:bg-neutral-700"
            }`}
          >
            {origin === "All" ? "All titles" : origin === "ORIGINAL" ? "Telugu originals" : "Telugu dubbed"}
          </button>
        ))}
      </div>

      {nothingMatches ? (
        <p className="mt-12 text-center text-sm text-neutral-400">
          No titles match those filters this week. Try clearing a filter.
        </p>
      ) : (
        <>
          {hasThisWeek &&
            filtered!.thisWeek.map((group) => <PlatformSection key={group.platform} group={group} />)}

          {hasStillNew && (
            <section className="mt-12 border-t border-neutral-800 pt-8">
              <h2 className="text-xl font-bold">Still new</h2>
              <p className="mt-1 text-sm text-neutral-400">From the last few weeks, in case you missed them.</p>
              {filtered!.stillNew.map((group) => (
                <PlatformSection key={group.platform} group={group} />
              ))}
            </section>
          )}

          {hasComingSoon && (
            <section className="mt-12 border-t border-neutral-800 pt-8">
              <h2 className="text-xl font-bold">Coming soon</h2>
              <p className="mt-1 text-sm text-neutral-400">Announced for the next few weeks.</p>
              {filtered!.comingSoon.map((group) => (
                <PlatformSection key={group.platform} group={group} />
              ))}
            </section>
          )}
        </>
      )}

      {/* Sources note: honest about where the list comes from */}
      <footer className="mt-12 rounded-xl border border-neutral-800 bg-neutral-900/60 p-4 text-xs leading-relaxed text-neutral-400">
        <p>
          {data.sourcesNote ??
            "Dates from TMDB digital releases plus a weekly check of 123Telugu, Hyderabad Mail and TeluguSwag."}
        </p>
        {!data.tmdbLive && (
          <p className="mt-1 text-amber-300">
            Live TMDB check unavailable right now — showing the curated weekly list only.
          </p>
        )}
      </footer>
    </div>
  );
}
