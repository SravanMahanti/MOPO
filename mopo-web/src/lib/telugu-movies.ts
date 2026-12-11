import type { ApiResponse, Movie, PagedResponse } from "@/lib/types";
import { API_BASE } from "@/lib/api";

/**
 * Telugu movie buckets for the public homepage.
 *
 * The homepage pages through
 * `GET /api/v1/movies?originalLanguage=te&sort=newest` and buckets by
 * releaseDate. `originalLanguage=te` (Telugu-ORIGINAL films) is used
 * deliberately instead of the old `language=Telugu`: `language` matches
 * the spoken-languages display field, so it missed Telugu originals
 * whose spoken field lacked "Telugu" and included dubbed-in films.
 * `language` is kept only where spoken-availability is the intent —
 * that is not the case for these Telugu rails. With no `q`, the
 * backend returns display-tier films only, so context_only historical
 * records never leak into the homepage buckets.
 *
 * Caveat (fixed by R3-1): `sort=newest` used to put NULL releaseDate rows
 * first (Postgres DESC nulls-first). The backend now orders nulls last
 * (explicit CASE in the query), so paging fills the dated buckets first
 * and null-dated films land in Date TBA.
 * Plain fetch is used (not the api client) so a public page never redirects
 * an anonymous visitor to sign-in on a 401.
 */

export interface TeluguBuckets {
  latest: Movie[];
  recent: Movie[];
  upcoming: Movie[];
  anticipated: Movie[];
  dateTba: Movie[];
  totalTelugu: number;
}

const PAGE_SIZE = 36;
const MAX_PAGES = 10;
const LATEST_DAYS = 30;
const RECENT_DAYS = 90;

function fetchWithTimeout(url: string, timeoutMs: number): Promise<Response> {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  return fetch(url, { credentials: "include", signal: controller.signal }).finally(() =>
    clearTimeout(timer)
  );
}

async function fetchTeluguPage(page: number, timeoutMs: number): Promise<PagedResponse<Movie> | null> {
  try {
    const res = await fetchWithTimeout(
      `${API_BASE}/api/v1/movies?originalLanguage=te&sort=newest&page=${page}&size=${PAGE_SIZE}`,
      timeoutMs
    );
    if (!res.ok) return null;
    const body = (await res.json()) as ApiResponse<PagedResponse<Movie>>;
    return body?.data ?? null;
  } catch {
    return null;
  }
}

function parseDate(value?: string): Date | null {
  if (!value) return null;
  const d = new Date(`${value}T00:00:00`);
  return Number.isNaN(d.getTime()) ? null : d;
}

export async function fetchTeluguBuckets(): Promise<TeluguBuckets> {
  const empty: TeluguBuckets = {
    latest: [],
    recent: [],
    upcoming: [],
    anticipated: [],
    dateTba: [],
    totalTelugu: 0,
  };

  const today = new Date();
  today.setHours(0, 0, 0, 0);
  const latestFrom = new Date(today);
  latestFrom.setDate(today.getDate() - LATEST_DAYS);
  const recentFrom = new Date(today);
  recentFrom.setDate(today.getDate() - RECENT_DAYS);

  const dated: Movie[] = [];
  const nullDated: Movie[] = [];
  let totalTelugu = 0;

  for (let page = 0; page < MAX_PAGES; page++) {
    // First call can hit a cold backend (~132s); later calls are ~1s.
    const data = await fetchTeluguPage(page, page === 0 ? 240_000 : 60_000);
    if (!data) break;
    totalTelugu = data.totalItems ?? totalTelugu;
    const items = data.items ?? [];
    if (items.length === 0) break;
    for (const m of items) {
      if (parseDate(m.releaseDate)) dated.push(m);
      else nullDated.push(m);
    }
    // Stop early once we have enough dated films to fill every bucket.
    const upcomingCount = dated.filter((m) => (parseDate(m.releaseDate) as Date) > today).length;
    const recentCount = dated.filter((m) => {
      const d = parseDate(m.releaseDate) as Date;
      return d <= today && d >= recentFrom;
    }).length;
    if (upcomingCount >= 12 && recentCount >= 14 && !data.hasNext) break;
    if (upcomingCount >= 12 && recentCount >= 14 && page >= 2) break;
    if (!data.hasNext) break;
  }

  const latest: Movie[] = [];
  const recent: Movie[] = [];
  const upcoming: Movie[] = [];
  for (const m of dated) {
    const d = parseDate(m.releaseDate) as Date;
    if (d > today) upcoming.push(m);
    else if (d >= latestFrom) latest.push(m);
    else if (d >= recentFrom) recent.push(m);
  }

  // Newest-first within each bucket (the API already returns newest first,
  // but keep the order explicit after filtering).
  const byDateDesc = (a: Movie, b: Movie) =>
    (parseDate(b.releaseDate) as Date).getTime() - (parseDate(a.releaseDate) as Date).getTime();
  latest.sort(byDateDesc);
  recent.sort(byDateDesc);
  upcoming.sort((a, b) => (parseDate(a.releaseDate) as Date).getTime() - (parseDate(b.releaseDate) as Date).getTime());

  const byPopularity = (a: Movie, b: Movie) => (b.popularity ?? 0) - (a.popularity ?? 0);
  const anticipated = [...upcoming].sort(byPopularity).slice(0, 5);
  const dateTba = [...nullDated].sort(byPopularity).slice(0, 3);

  return {
    latest: latest.slice(0, 7),
    recent: recent.slice(0, 6),
    upcoming: upcoming.slice(0, 6),
    anticipated,
    dateTba,
    totalTelugu,
  };
}

/** The hero feature: RRR (2022), the grand-premiere showcase. */
export async function fetchHeroMovie(): Promise<Movie | null> {
  try {
    const res = await fetchWithTimeout(
      `${API_BASE}/api/v1/movies?q=RRR&originalLanguage=te&size=5&sort=popular`,
      240_000
    );
    if (!res.ok) return null;
    const body = (await res.json()) as ApiResponse<PagedResponse<Movie>>;
    const items = body?.data?.items ?? [];
    return items.find((m) => m.title.trim().toLowerCase() === "rrr") ?? items[0] ?? null;
  } catch {
    return null;
  }
}

export function formatReleaseDate(value?: string): string {
  const d = parseDate(value);
  if (!d) return "Date TBA";
  return d.toLocaleDateString("en-IN", { month: "short", day: "numeric", year: "numeric" });
}
