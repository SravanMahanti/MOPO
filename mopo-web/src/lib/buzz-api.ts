/**
 * Studio Buzz API client — deliberately self-contained.
 *
 * Mirrors the transport conventions of lib/api.ts (same base URL env var,
 * HttpOnly cookie session via credentials:"include", X-XSRF-TOKEN header on
 * mutations, one silent refresh-and-retry on 401) without importing or
 * modifying it, so the buzz feature can land independently.
 *
 * Endpoint contract assumed (backend: com.mopo.buzz, /api/v1/buzz/**):
 *   GET    /api/v1/buzz/tracked                      -> TrackedMovie[]
 *   POST   /api/v1/buzz/tracked                      -> TrackedMovie
 *   GET    /api/v1/buzz/tracked/{id}/summary         -> BuzzSummary
 *   POST   /api/v1/buzz/tracked/{id}/ingest          -> IngestResult
 *   GET    /api/v1/buzz/tracked/{id}/brief           -> DailyBrief | null
 *   GET    /api/v1/buzz/tracked/{id}/alerts          -> BuzzAlert[]
 *   GET    /api/v1/buzz/tracked/{id}/news            -> NewsItem[]
 *   GET    /api/v1/buzz/tracked/{id}/embeds          -> CuratedEmbed[]
 *   POST   /api/v1/buzz/tracked/{id}/embeds {url}    -> CuratedEmbed
 *   DELETE /api/v1/buzz/tracked/{id}/embeds/{embedId}
 * Responses may be wrapped in the standard ApiResponse<T> envelope
 * ({success, data, error}) or returned bare — both are accepted.
 * Shares may arrive as 0..1 fractions or 0..100 percents — normalized here.
 * Field-name drift is absorbed in the normalizers below; UI code only ever
 * sees the strict types exported from this file.
 */

const API_BASE = process.env.NEXT_PUBLIC_API_URL || "http://localhost:8081";
const BUZZ = "/api/v1/buzz";

/* ------------------------------------------------------------------ types */

export type BuzzPhase = "pre" | "release" | "post" | "unknown";

export interface TrackedMovie {
  id: string;
  title: string;
  teluguTitle: string | null;
  hero: string | null;
  releaseDate: string | null; // ISO date
  phase: BuzzPhase;
}

export interface SentimentSummary {
  /** Shares of classified comments, 0..1. Null when not reported. */
  positiveShare: number | null;
  negativeShare: number | null;
  neutralShare: number | null;
  /** Low-confidence classifications excluded from the headline shares. */
  uncertainShare: number | null;
  /** Number of classified comments behind the shares. */
  n: number;
  /** 95% CI for the positive share, 0..1. */
  ci95Low: number | null;
  ci95High: number | null;
  /** Near-duplicate / copy-paste share of sampled comments, 0..1. */
  duplicationRate: number | null;
  /** Positive share after collapsing duplicates, when reported. */
  adjustedPositiveShare: number | null;
  windowLabel: string | null;
}

export interface AspectScore {
  key: string;
  label: string;
  positiveShare: number | null;
  negativeShare: number | null;
  mentions: number;
}

export interface VelocityPoint {
  at: string; // ISO timestamp or date label
  /** Views/hour across tracked videos, when reported. */
  viewsPerHour: number | null;
  /** Fallback series: mention/comment volume. */
  mentions: number | null;
}

export interface BuzzTopic {
  label: string;
  mentions: number;
  /** Net sentiment -1..1, when reported. */
  netSentiment: number | null;
  trend: "rising" | "falling" | "steady" | null;
}

export interface BuzzAlert {
  id: string;
  severity: "info" | "warning" | "critical";
  title: string;
  detail: string | null;
  createdAt: string | null;
}

export interface DailyBrief {
  date: string | null;
  verdict: string | null;
  body: string | null;
  generatedAt: string | null;
}

export interface NewsItem {
  title: string;
  url: string;
  domain: string | null;
  publishedAt: string | null;
  tone: number | null;
}

export interface CuratedEmbed {
  id: string;
  url: string;
  authorName: string | null;
  authorHandle: string | null;
  /** Server-fetched oEmbed HTML (omit_script=1, theme=dark, dnt=true).
   *  The ONLY HTML the UI will ever inject for an embed. */
  html: string | null;
  status: "live" | "dead" | "unknown";
  createdAt: string | null;
}

export interface IngestStatus {
  /** False when the server has no YouTube API key / ingestion is off. */
  enabled: boolean | null; // null = server did not say
  reason: string | null;
  quotaUsedToday: number | null;
  quotaLimitToday: number | null;
  lastRunAt: string | null;
}

export interface BuzzSummary {
  sentiment: SentimentSummary | null;
  aspects: AspectScore[];
  velocity: VelocityPoint[];
  topics: BuzzTopic[];
  ingest: IngestStatus;
  /** Present only if the backend folds these into the summary payload. */
  alerts: BuzzAlert[] | null;
  brief: DailyBrief | null;
  news: NewsItem[] | null;
  updatedAt: string | null;
}

export interface IngestResult {
  accepted: boolean;
  message: string | null;
  ingest: IngestStatus;
}

export interface NewTrackedMovie {
  title: string;
  teluguTitle?: string;
  hero?: string;
  releaseDate?: string;
}

export class BuzzApiError extends Error {
  status: number;
  constructor(message: string, status: number) {
    super(message);
    this.name = "BuzzApiError";
    this.status = status;
  }
}

/* -------------------------------------------------------------- transport */

function xsrfFromCookie(): string | null {
  if (typeof document === "undefined") return null;
  const match = document.cookie.match(/(?:^|;\s*)XSRF-TOKEN=([^;]*)/);
  return match ? decodeURIComponent(match[1]) : null;
}

async function ensureCsrf(): Promise<string | null> {
  const existing = xsrfFromCookie();
  if (existing) return existing;
  try {
    const res = await fetch(`${API_BASE}/api/v1/auth/csrf`, { credentials: "include" });
    if (!res.ok) return xsrfFromCookie();
    const body = (await res.json().catch(() => null)) as
      | { data?: { csrfToken?: string } }
      | null;
    return body?.data?.csrfToken ?? xsrfFromCookie();
  } catch {
    return null;
  }
}

let refreshInFlight: Promise<boolean> | null = null;
function tryRefresh(): Promise<boolean> {
  if (!refreshInFlight) {
    refreshInFlight = (async () => {
      try {
        const csrf = await ensureCsrf();
        const res = await fetch(`${API_BASE}/api/v1/auth/refresh`, {
          method: "POST",
          credentials: "include",
          headers: {
            "Content-Type": "application/json",
            ...(csrf ? { "X-XSRF-TOKEN": csrf } : {}),
          },
        });
        return res.ok;
      } catch {
        return false;
      } finally {
        refreshInFlight = null;
      }
    })();
  }
  return refreshInFlight;
}

async function request<T>(path: string, init: RequestInit = {}, retried = false): Promise<T> {
  const method = (init.method ?? "GET").toUpperCase();
  const headers: Record<string, string> = { "Content-Type": "application/json" };
  if (method !== "GET" && method !== "HEAD") {
    const csrf = await ensureCsrf();
    if (csrf) headers["X-XSRF-TOKEN"] = csrf;
  }

  let res: Response;
  try {
    res = await fetch(`${API_BASE}${path}`, {
      ...init,
      credentials: "include",
      headers: { ...headers, ...(init.headers as Record<string, string> | undefined) },
    });
  } catch {
    throw new BuzzApiError("Could not reach the MOPO server. Check your connection and retry.", 0);
  }

  const isJson = (res.headers.get("content-type") ?? "").includes("application/json");
  const body: unknown = isJson ? await res.json().catch(() => null) : null;

  if (!res.ok) {
    if (res.status === 401 && !retried && (await tryRefresh())) {
      return request<T>(path, init, true);
    }
    const msg =
      (isRecord(body) && (str(body.error) ?? str(body.message))) ||
      (res.status === 401 || res.status === 403
        ? "Your session has expired. Sign in again to view studio buzz."
        : res.status === 404
          ? "Buzz data is not available yet (endpoint not found)."
          : `Request failed (${res.status}).`);
    throw new BuzzApiError(msg, res.status);
  }

  if (!isJson) {
    throw new BuzzApiError("The server returned an unexpected response.", res.status);
  }
  // Unwrap the standard envelope when present.
  if (isRecord(body) && "success" in body && "data" in body) {
    if (body.success === false) {
      throw new BuzzApiError(str(body.error) ?? "Request failed.", res.status);
    }
    return body.data as T;
  }
  return body as T;
}

/* ------------------------------------------------------------ normalizers */

type Rec = Record<string, unknown>;
const isRecord = (v: unknown): v is Rec => typeof v === "object" && v !== null && !Array.isArray(v);
const str = (v: unknown): string | null =>
  typeof v === "string" && v.trim() !== "" ? v : typeof v === "number" ? String(v) : null;
const num = (v: unknown): number | null => {
  const n = typeof v === "number" ? v : typeof v === "string" ? Number(v) : NaN;
  return Number.isFinite(n) ? n : null;
};
/** Accept 0..1 fractions or 0..100 percents; always return 0..1. */
const share = (v: unknown): number | null => {
  const n = num(v);
  if (n === null) return null;
  const frac = n > 1 ? n / 100 : n;
  return Math.min(1, Math.max(0, frac));
};
const arr = (v: unknown): unknown[] => (Array.isArray(v) ? v : []);
const pick = (r: Rec, ...keys: string[]): unknown => {
  for (const k of keys) if (r[k] !== undefined && r[k] !== null) return r[k];
  return undefined;
};

export function phaseFor(releaseDate: string | null, backendPhase?: unknown): BuzzPhase {
  const p = str(backendPhase)?.toLowerCase();
  if (p === "pre" || p === "pre-release" || p === "prerelease") return "pre";
  if (p === "release" || p === "release-week" || p === "release_week") return "release";
  if (p === "post" || p === "post-release" || p === "postrelease") return "post";
  if (!releaseDate) return "unknown";
  const rel = new Date(releaseDate + (releaseDate.length === 10 ? "T00:00:00" : ""));
  if (Number.isNaN(rel.getTime())) return "unknown";
  const days = Math.floor((Date.now() - rel.getTime()) / 86_400_000);
  if (days < 0) return "pre";
  if (days <= 7) return "release";
  return "post";
}

function toMovie(raw: unknown): TrackedMovie | null {
  if (!isRecord(raw)) return null;
  const id = str(pick(raw, "id", "movieId", "trackedMovieId"));
  const title = str(pick(raw, "title", "name", "titleEn"));
  if (!id || !title) return null;
  const releaseDate = str(pick(raw, "releaseDate", "release_date"));
  return {
    id,
    title,
    teluguTitle: str(pick(raw, "teluguTitle", "telugu_title", "titleTe")),
    hero: str(pick(raw, "hero", "leadActor", "heroName")),
    releaseDate,
    phase: phaseFor(releaseDate, raw.phase ?? raw.trackingPhase),
  };
}

function toIngest(raw: unknown): IngestStatus {
  const r = isRecord(raw) ? raw : {};
  const configured = pick(r, "youtubeConfigured", "youtube_configured", "configured");
  const enabledRaw = pick(r, "enabled", "ingestEnabled", "ingest_enabled");
  const enabled =
    typeof enabledRaw === "boolean"
      ? enabledRaw
      : typeof configured === "boolean"
        ? configured
        : null;
  return {
    enabled,
    reason:
      str(pick(r, "reason", "disabledReason", "message")) ??
      (enabled === false ? "Ingestion is disabled on the server (no YouTube API key configured)." : null),
    quotaUsedToday: num(pick(r, "quotaUsedToday", "searchCallsUsedToday", "quotaUsed")),
    quotaLimitToday: num(pick(r, "quotaLimitToday", "searchCallLimit", "quotaLimit")),
    lastRunAt: str(pick(r, "lastRunAt", "lastIngestAt", "last_run_at")),
  };
}

function toSentiment(raw: unknown): SentimentSummary | null {
  if (!isRecord(raw)) return null;
  const ci = isRecord(raw.ci95) ? raw.ci95 : isRecord(raw.confidenceInterval) ? raw.confidenceInterval : {};
  return {
    positiveShare: share(pick(raw, "positiveShare", "positive", "positivePct")),
    negativeShare: share(pick(raw, "negativeShare", "negative", "negativePct")),
    neutralShare: share(pick(raw, "neutralShare", "neutral", "neutralPct")),
    uncertainShare: share(pick(raw, "uncertainShare", "uncertain", "uncertainPct")),
    n: num(pick(raw, "n", "sampleSize", "classifiedCount", "totalClassified")) ?? 0,
    ci95Low: share(pick(raw, "ci95Low", "ciLow") ?? ci.low),
    ci95High: share(pick(raw, "ci95High", "ciHigh") ?? ci.high),
    duplicationRate: share(pick(raw, "duplicationRate", "duplicateRate", "duplication")),
    adjustedPositiveShare: share(pick(raw, "adjustedPositiveShare", "adjustedPositive")),
    windowLabel: str(pick(raw, "windowLabel", "window", "periodLabel")),
  };
}

const ASPECT_LABELS: Record<string, string> = {
  bgm: "BGM / music",
  music: "BGM / music",
  comedy: "Comedy",
  runtime: "Runtime",
  story: "Story",
  acting: "Acting",
  hero: "Hero",
  heroine: "Heroine",
  vfx: "VFX",
  direction: "Direction",
  pricing: "Ticket pricing",
  price: "Ticket pricing",
};

function toAspects(raw: unknown): AspectScore[] {
  // Accept either a list of aspect rows or a map keyed by aspect name.
  const rows: Array<[string, Rec]> = Array.isArray(raw)
    ? raw.filter(isRecord).map((r) => [str(pick(r, "key", "aspect", "name")) ?? "", r])
    : isRecord(raw)
      ? Object.entries(raw).filter(([, v]) => isRecord(v)) as Array<[string, Rec]>
      : [];
  return rows
    .filter(([key]) => key !== "")
    .map(([key, r]) => ({
      key: key.toLowerCase(),
      label: str(r.label) ?? ASPECT_LABELS[key.toLowerCase()] ?? key,
      positiveShare: num(r.mentions) && num(r.positive) !== null && (num(r.positive) ?? 0) > 1
        ? (num(r.positive) ?? 0) / (num(r.mentions) ?? 1)
        : share(pick(r, "positiveShare", "positive", "positivePct")),
      negativeShare: num(r.mentions) && num(r.negative) !== null && (num(r.negative) ?? 0) > 1
        ? (num(r.negative) ?? 0) / (num(r.mentions) ?? 1)
        : share(pick(r, "negativeShare", "negative", "negativePct")),
      mentions: num(pick(r, "mentions", "n", "count")) ?? 0,
    }));
}

function toVelocity(raw: unknown): VelocityPoint[] {
  return arr(raw)
    .filter(isRecord)
    .map((r) => ({
      at: str(pick(r, "at", "timestamp", "time", "date", "bucketStart")) ?? "",
      viewsPerHour: num(pick(r, "viewsPerHour", "views_per_hour", "viewVelocity")),
      mentions: num(pick(r, "mentions", "comments", "commentCount", "volume")),
    }))
    .filter((p) => p.at !== "" && (p.viewsPerHour !== null || p.mentions !== null))
    .sort((a, b) => a.at.localeCompare(b.at));
}

function toTopics(raw: unknown): BuzzTopic[] {
  return arr(raw)
    .filter(isRecord)
    .map((r) => {
      const trend = str(r.trend)?.toLowerCase();
      return {
        label: str(pick(r, "label", "name", "topic")) ?? "",
        mentions: num(pick(r, "mentions", "count", "n")) ?? 0,
        netSentiment: num(pick(r, "netSentiment", "sentiment")),
        trend:
          trend === "rising" || trend === "up"
            ? ("rising" as const)
            : trend === "falling" || trend === "down"
              ? ("falling" as const)
              : trend === "steady" || trend === "flat"
                ? ("steady" as const)
                : null,
      };
    })
    .filter((t) => t.label !== "");
}

function toAlerts(raw: unknown): BuzzAlert[] {
  return arr(raw)
    .filter(isRecord)
    .map((r, i) => {
      const sev = str(r.severity)?.toLowerCase();
      return {
        id: str(r.id) ?? `alert-${i}`,
        severity:
          sev === "critical" || sev === "high"
            ? ("critical" as const)
            : sev === "warning" || sev === "medium"
              ? ("warning" as const)
              : ("info" as const),
        title: str(pick(r, "title", "message", "headline")) ?? "",
        detail: str(pick(r, "detail", "description", "body")),
        createdAt: str(pick(r, "createdAt", "at", "timestamp")),
      };
    })
    .filter((a) => a.title !== "");
}

function toBrief(raw: unknown): DailyBrief | null {
  if (!isRecord(raw)) return null;
  const brief: DailyBrief = {
    date: str(pick(raw, "date", "briefDate")),
    verdict: str(pick(raw, "verdict", "headline", "summary")),
    body: str(pick(raw, "body", "text", "content", "markdown")),
    generatedAt: str(pick(raw, "generatedAt", "createdAt")),
  };
  return brief.verdict || brief.body ? brief : null;
}

function toNews(raw: unknown): NewsItem[] {
  return arr(raw)
    .filter(isRecord)
    .map((r) => ({
      title: str(pick(r, "title", "headline")) ?? "",
      url: str(pick(r, "url", "link")) ?? "",
      domain: str(pick(r, "domain", "source", "publisher")),
      publishedAt: str(pick(r, "publishedAt", "published_at", "date", "seenAt")),
      tone: num(r.tone),
    }))
    .filter((n) => n.title !== "" && /^https?:\/\//.test(n.url));
}

function toEmbed(raw: unknown): CuratedEmbed | null {
  if (!isRecord(raw)) return null;
  const id = str(pick(raw, "id", "embedId"));
  const url = str(pick(raw, "url", "postUrl", "tweetUrl"));
  if (!id || !url) return null;
  const status = str(raw.status)?.toLowerCase();
  return {
    id,
    url,
    authorName: str(pick(raw, "authorName", "author_name", "author")),
    authorHandle: str(pick(raw, "authorHandle", "author_handle", "handle")),
    html: str(pick(raw, "html", "oembedHtml", "embedHtml")),
    status: status === "dead" || status === "deleted" ? "dead" : status === "live" ? "live" : "unknown",
    createdAt: str(pick(raw, "createdAt", "addedAt")),
  };
}

/* ------------------------------------------------------------------- API */

export async function listTrackedMovies(): Promise<TrackedMovie[]> {
  const data = await request<unknown>(`${BUZZ}/tracked`);
  const rows = Array.isArray(data) ? data : isRecord(data) ? arr(pick(data, "movies", "items")) : [];
  return rows.map(toMovie).filter((m): m is TrackedMovie => m !== null);
}

export async function addTrackedMovie(input: NewTrackedMovie): Promise<TrackedMovie> {
  const data = await request<unknown>(`${BUZZ}/tracked`, {
    method: "POST",
    body: JSON.stringify({
      titleEn: input.title,
      titleTe: input.teluguTitle || undefined,
      heroName: input.hero || undefined,
      releaseDate: input.releaseDate || undefined,
    }),
  });
  const movie = toMovie(data);
  if (!movie) throw new BuzzApiError("Movie was saved but the server response was unexpected. Refresh to see it.", 200);
  return movie;
}

export async function getBuzzSummary(movieId: string): Promise<BuzzSummary> {
  const data = await request<unknown>(`${BUZZ}/tracked/${encodeURIComponent(movieId)}/dashboard`);
  const r = isRecord(data) ? data : {};
  // Backend Summary is flat: {sampleN, headlineN, positive:{share,ciLow,ciHigh}, ...}
  const flatSentiment = isRecord(r.positive) ? {
    positiveShare: (r.positive as Rec).share, negativeShare: isRecord(r.negative) ? r.negative.share : null,
    neutralShare: isRecord(r.neutral) ? r.neutral.share : null,
    uncertainShare: isRecord(r.uncertain) ? r.uncertain.share : null,
    n: r.headlineN ?? r.sampleN, ci95Low: (r.positive as Rec).ciLow,
    ci95High: (r.positive as Rec).ciHigh, duplicationRate: r.duplicationRate,
  } : null;
  return {
    sentiment: toSentiment(pick(r, "sentiment", "sentimentSummary") ?? flatSentiment),
    aspects: toAspects(pick(r, "aspects", "aspectHeatmap", "aspectScores")),
    velocity: toVelocity(pick(r, "velocity", "velocitySeries", "trend")),
    topics: toTopics(pick(r, "topics", "topicClusters")),
    ingest: toIngest(pick(r, "ingest", "ingestStatus", "status")),
    alerts: r.alerts !== undefined ? toAlerts(r.alerts) : null,
    brief: r.brief !== undefined ? toBrief(r.brief) : null,
    news: r.news !== undefined ? toNews(r.news) : null,
    updatedAt: str(pick(r, "updatedAt", "generatedAt", "asOf")),
  };
}

export async function triggerIngest(movieId: string): Promise<IngestResult> {
  const data = await request<unknown>(`${BUZZ}/tracked/${encodeURIComponent(movieId)}/ingest`, {
    method: "POST",
    body: JSON.stringify({}),
  });
  const r = isRecord(data) ? data : {};
  const status = str(r.status)?.toLowerCase();
  return {
    accepted: status !== "disabled" && status !== "rejected" && r.accepted !== false,
    message: str(pick(r, "message", "detail", "reason")),
    ingest: toIngest(pick(r, "ingest", "ingestStatus") ?? r),
  };
}

export async function getDailyBrief(movieId: string): Promise<DailyBrief | null> {
  const data = await request<unknown>(`${BUZZ}/tracked/${encodeURIComponent(movieId)}/brief`);
  return toBrief(data);
}

export async function getAlerts(movieId: string): Promise<BuzzAlert[]> {
  const data = await request<unknown>(`${BUZZ}/tracked/${encodeURIComponent(movieId)}/alerts`);
  return toAlerts(Array.isArray(data) ? data : isRecord(data) ? pick(data, "alerts", "items") : []);
}

export async function getNews(movieId: string): Promise<NewsItem[]> {
  const data = await request<unknown>(`${BUZZ}/tracked/${encodeURIComponent(movieId)}/news`);
  return toNews(Array.isArray(data) ? data : isRecord(data) ? pick(data, "news", "items", "articles") : []);
}

export async function listEmbeds(movieId: string): Promise<CuratedEmbed[]> {
  const data = await request<unknown>(`${BUZZ}/tracked/${encodeURIComponent(movieId)}/embeds`);
  const rows = Array.isArray(data) ? data : isRecord(data) ? arr(pick(data, "embeds", "items")) : [];
  return rows.map(toEmbed).filter((e): e is CuratedEmbed => e !== null);
}

export async function addEmbed(movieId: string, url: string): Promise<CuratedEmbed> {
  const data = await request<unknown>(`${BUZZ}/tracked/${encodeURIComponent(movieId)}/embeds`, {
    method: "POST",
    body: JSON.stringify({ url }),
  });
  const embed = toEmbed(data);
  if (!embed) throw new BuzzApiError("Post was saved but the server response was unexpected. Refresh to see it.", 200);
  return embed;
}

export async function deleteEmbed(movieId: string, embedId: string): Promise<void> {
  await request<unknown>(
    `${BUZZ}/embeds/${encodeURIComponent(embedId)}`,
    { method: "DELETE" }
  );
}

/** Client-side gate for curated X posts: only canonical status URLs. */
export function validateXPostUrl(raw: string): { ok: true; url: string } | { ok: false; error: string } {
  const trimmed = raw.trim();
  let parsed: URL;
  try {
    parsed = new URL(trimmed);
  } catch {
    return { ok: false, error: "Paste a full post URL, e.g. https://x.com/handle/status/1234567890" };
  }
  const host = parsed.hostname.toLowerCase().replace(/^www\./, "").replace(/^mobile\./, "");
  if (parsed.protocol !== "https:" && parsed.protocol !== "http:") {
    return { ok: false, error: "Only http(s) post URLs are accepted." };
  }
  if (host !== "x.com" && host !== "twitter.com") {
    return { ok: false, error: "Only x.com or twitter.com post URLs are accepted — never paste embed HTML." };
  }
  const match = parsed.pathname.match(/^\/([A-Za-z0-9_]{1,15})\/status\/(\d+)\/?$/);
  if (!match) {
    return { ok: false, error: "That doesn't look like a post URL. Expected /<handle>/status/<id>." };
  }
  return { ok: true, url: `https://x.com/${match[1]}/status/${match[2]}` };
}
