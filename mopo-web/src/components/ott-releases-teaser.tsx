"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { fetchOttReleases, formatOttDate, type OttReleasesResponse } from "@/lib/ott-releases";

/**
 * Compact "This week on OTT" section for the homepage: the first few of
 * this week's premieres, linking to the full /ott-releases page.
 * Silent on error — a failed fetch hides the section instead of showing
 * a broken block on the homepage.
 */
export function OttReleasesTeaser() {
  const [data, setData] = useState<OttReleasesResponse | null>(null);

  useEffect(() => {
    let cancelled = false;
    fetchOttReleases()
      .then((res) => {
        if (!cancelled) setData(res);
      })
      .catch(() => {
        // Silent: the homepage must not show a broken OTT section.
      });
    return () => {
      cancelled = true;
    };
  }, []);

  // Round 4: the teaser used to vanish whenever totalThisWeek was 0 —
  // and a week with no new premieres is the common case, so the section
  // was invisible most weeks. Fall back to the "Still new" titles instead
  // (labelled as such), and only hide when there is nothing at all to
  // show. A failed fetch still hides the section, by design.
  if (!data) {
    return null;
  }
  const showingThisWeek = data.totalThisWeek > 0;
  // Defensive: a malformed payload must render nothing, never crash the
  // homepage (the missing unwrap did exactly that — see fetchOttReleases).
  const groups = (showingThisWeek ? data.thisWeek : data.stillNew) ?? [];
  const highlights = groups.flatMap((g) => g.titles).slice(0, 6);
  if (highlights.length === 0) {
    return null;
  }

  return (
    <section className="mx-auto mt-12 max-w-6xl px-4 sm:px-6" aria-label="This week on OTT">
      <div className="mb-4 flex items-end justify-between gap-4">
        <div>
          <p className="text-xs font-semibold uppercase tracking-[0.2em] text-[#E8B84B]">This week on OTT</p>
          <h2 className="mt-1 text-2xl font-bold text-white">
            {showingThisWeek
              ? `${data.totalThisWeek} ${data.totalThisWeek === 1 ? "title" : "titles"} streaming this week`
              : "Still new on OTT"}
          </h2>
        </div>
        <Link
          href="/ott-releases"
          className="shrink-0 rounded-full border border-neutral-700 px-4 py-2 text-sm font-medium text-white transition hover:border-white"
        >
          See all →
        </Link>
      </div>
      <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-6">
        {highlights.map((entry) => (
          <Link
            key={`${entry.platform}-${entry.title}`}
            href={entry.movieId ? `/b2c/movies/${entry.movieId}` : "/ott-releases"}
            className="overflow-hidden rounded-xl border border-neutral-800 bg-neutral-900/60 transition hover:border-neutral-600"
          >
            <div className="relative aspect-[2/3] w-full overflow-hidden bg-neutral-800">
              {entry.posterUrl ? (
                // eslint-disable-next-line @next/next/no-img-element
                <img
                  src={entry.posterUrl}
                  alt={entry.title}
                  loading="lazy"
                  className="h-full w-full object-cover"
                />
              ) : (
                <div className="flex h-full w-full flex-col items-center justify-center gap-1 px-2 text-center">
                  <span className="text-2xl">🎬</span>
                  <span className="line-clamp-3 text-xs font-medium text-neutral-300">{entry.title}</span>
                </div>
              )}
            </div>
            <div className="p-2.5">
              <p className="line-clamp-1 text-sm font-semibold text-white">{entry.title}</p>
              <p className="mt-0.5 text-xs text-neutral-400">
                {entry.platform} · {formatOttDate(entry.ottReleaseDate)}
              </p>
            </div>
          </Link>
        ))}
      </div>
    </section>
  );
}
