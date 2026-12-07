import { publicGet } from "./api";
import type { ApiResponse } from "./types";

export type OttReleaseOrigin = "ORIGINAL" | "DUBBED";

export interface OttReleaseEntry {
  title: string;
  platform: string;
  ottReleaseDate: string;
  origin: OttReleaseOrigin;
  movieId?: number | null;
  posterUrl?: string | null;
  genre?: string | null;
  runtimeMinutes?: number | null;
  tmdbRating?: number | null;
  source?: string | null;
}

export interface OttPlatformGroup {
  platform: string;
  titles: OttReleaseEntry[];
}

export interface OttReleasesResponse {
  weekStart: string;
  weekEnd: string;
  totalThisWeek: number;
  thisWeek: OttPlatformGroup[];
  stillNew: OttPlatformGroup[];
  comingSoon: OttPlatformGroup[];
  tmdbLive: boolean;
  tmdbTitlesFound: number;
  sourcesNote?: string | null;
}

/** Public read of the weekly OTT releases — never bounces to login. */
export async function fetchOttReleases(): Promise<OttReleasesResponse> {
  // Round 4 — HOMEPAGE / OTT-PAGE CRASH root cause: the backend wraps
  // every response in ApiResponse { success, data, timestamp }, but this
  // returned the raw body as if it were the payload. So totalThisWeek /
  // thisWeek / stillNew were all undefined, and the teaser
  // (data.thisWeek.flatMap) and the OTT page (spreading data.thisWeek)
  // threw the moment a slow fetch finally resolved — the "Application
  // error: a client-side exception" seen 3x on the homepage and on
  // /ott-releases "Try again". Unwrap data here, once.
  const res = await publicGet<ApiResponse<OttReleasesResponse>>("/api/v1/ott-releases");
  if (!res?.data) {
    throw new Error("OTT releases service returned no data.");
  }
  return res.data;
}

/** "Mon 30 Nov – Sun 6 Dec" from ISO week dates. */
export function formatWeekRange(weekStart: string, weekEnd: string): string {
  const start = new Date(`${weekStart}T00:00:00`);
  const end = new Date(`${weekEnd}T00:00:00`);
  const fmt = (d: Date) => d.toLocaleDateString("en-IN", { day: "numeric", month: "short" });
  return `${fmt(start)} – ${fmt(end)}`;
}

/** "4 Dec" from an ISO date. */
export function formatOttDate(isoDate: string): string {
  const d = new Date(`${isoDate}T00:00:00`);
  return d.toLocaleDateString("en-IN", { day: "numeric", month: "short" });
}

export function formatRuntime(minutes?: number | null): string | null {
  if (!minutes || minutes <= 0) return null;
  const h = Math.floor(minutes / 60);
  const m = minutes % 60;
  return h > 0 ? `${h}h ${m}m` : `${m}m`;
}
