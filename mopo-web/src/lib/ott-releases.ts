import { publicGet } from "./api";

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
  const data = await publicGet<OttReleasesResponse>("/api/v1/ott-releases");
  if (!data) {
    throw new Error("OTT releases service returned no data.");
  }
  return data;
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
