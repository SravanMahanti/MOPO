"use client";

import { useEffect, useRef, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { motion } from "framer-motion";
import { Play, Video, ExternalLink, BadgeCheck, Instagram, Trash2, Plus, X, ChevronLeft, ChevronRight } from "lucide-react";
import { api, publicGet } from "@/lib/api";
import { useAuthStore } from "@/stores/auth-store";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import type { ApiResponse } from "@/lib/types";

/** Types the backend accepts for POST /api/v1/b2b/movies/{id}/content. */
const CONTENT_TYPES = [
  "TRAILER",
  "TEASER",
  "INTERVIEW",
  "SONG",
  "BTS",
  "TV_APPEARANCE",
  "EVENT",
  "INSTAGRAM_POST",
  "INSTAGRAM_REEL",
] as const;

/**
 * P2 — "Videos & interviews" on the movie detail page.
 *
 * Merges two public sources (both fetched with publicGet, so an anonymous
 * visitor is never bounced to login):
 *   - TMDB official videos: GET /api/v1/movies/{id}/videos
 *   - Producer-pasted content: GET /api/v1/movies/{id}/content
 * Dedupes by youtubeKey (the MovieContent version wins when it carries
 * extra metadata). The section renders ONLY when there is at least one
 * video — otherwise it returns null (clean empty state, no placeholder
 * cards). Cards sit in a horizontally scrollable rail (swipe on phones,
 * arrow buttons on desktop): every TMDB video type is shown — Trailer,
 * Teaser, Clip, Behind the Scenes, Featurette, Bloopers — plus any
 * producer-pasted content (INTERVIEW, SONG, TV appearances, Instagram),
 * each with its type badge. MOPO never hosts, re-streams, or re-uploads
 * video: YouTube plays inline in the card via the iframe embed,
 * Instagram renders via Meta's tokenless oEmbed HTML, and both link out
 * to the source.
 */

interface TmdbVideo {
  key: string;
  name: string;
  type: string;
  official: boolean;
  publishedAt?: string | null;
  site: string;
}

interface MovieContent {
  id: number;
  movieId: number;
  movieTitle?: string;
  type: string;
  platform: string;
  title: string;
  url: string;
  youtubeKey?: string | null;
  source?: string | null;
  durationSeconds?: number | null;
  verifiedActor?: boolean;
  addedById?: number | null;
  createdAt?: string;
}

type UnifiedItem =
  | {
      kind: "youtube";
      key: string;
      title: string;
      typeLabel: string;
      source?: string | null;
      official: boolean;
      durationSeconds?: number | null;
      verifiedActor: boolean;
      // Producer-pasted content only (TMDB videos have neither).
      contentId?: number;
      addedById?: number | null;
    }
  | {
      kind: "instagram";
      url: string;
      title: string;
      typeLabel: string;
      source?: string | null;
      verifiedActor: boolean;
      contentId?: number;
      addedById?: number | null;
    };

function formatDuration(seconds?: number | null): string | null {
  if (seconds == null || seconds <= 0) return null;
  const m = Math.floor(seconds / 60);
  const s = seconds % 60;
  return `${m}:${String(s).padStart(2, "0")}`;
}

/**
 * Fixed card width inside the horizontal videos rail: near-full-width on
 * phones (with a peek of the next card, so it is obvious there is more
 * to swipe to) and a fixed 320–340px card on larger screens. Cards are
 * flex items of the rail, so shrink-0 + snap-start keep each card whole
 * while scrolling.
 */
const RAIL_CARD_CLASS = "w-[85%] shrink-0 snap-start sm:w-[320px] lg:w-[340px]";

/** "Behind the Scenes" -> "BTS", "TRAILER" -> "Trailer", anything else as-is. */
function typeLabel(raw: string): string {
  const normalized = raw.replace(/_/g, " ").toLowerCase();
  if (normalized === "behind the scenes") return "BTS";
  if (normalized === "tv appearance") return "TV";
  if (normalized === "instagram post") return "Post";
  if (normalized === "instagram reel") return "Reel";
  return normalized.replace(/\b\w/g, (c) => c.toUpperCase());
}

function mergeItems(
  tmdbVideos: TmdbVideo[],
  content: MovieContent[],
): UnifiedItem[] {
  const items: UnifiedItem[] = [];
  const seenKeys = new Set<string>();

  // Producer-pasted content first (newest first from the backend).
  for (const c of content) {
    if (c.platform === "INSTAGRAM") {
      items.push({
        kind: "instagram",
        url: c.url,
        title: c.title,
        typeLabel: typeLabel(c.type),
        source: c.source,
        verifiedActor: c.verifiedActor ?? false,
        contentId: c.id,
        addedById: c.addedById,
      });
      continue;
    }
    if (!c.youtubeKey) continue;
    seenKeys.add(c.youtubeKey);
    items.push({
      kind: "youtube",
      key: c.youtubeKey,
      title: c.title,
      typeLabel: typeLabel(c.type),
      source: c.source,
      official: false,
      durationSeconds: c.durationSeconds,
      verifiedActor: c.verifiedActor ?? false,
      contentId: c.id,
      addedById: c.addedById,
    });
  }

  // TMDB official videos, skipping any key already covered by content.
  for (const v of tmdbVideos) {
    if (!v.key || seenKeys.has(v.key)) continue;
    seenKeys.add(v.key);
    items.push({
      kind: "youtube",
      key: v.key,
      title: v.name,
      typeLabel: typeLabel(v.type),
      source: undefined,
      official: v.official,
      durationSeconds: undefined,
      verifiedActor: false,
    });
  }

  return items;
}

function TypeBadge({ label }: { label: string }) {
  return (
    <span className="rounded-full bg-[var(--mopo-primary)]/15 px-2 py-0.5 text-[11px] font-bold uppercase tracking-wide text-[var(--mopo-primary)]">
      {label}
    </span>
  );
}

function YouTubeCard({
  item,
  playing,
  onPlay,
  canDelete,
  onDelete,
}: {
  item: Extract<UnifiedItem, { kind: "youtube" }>;
  playing: boolean;
  onPlay: () => void;
  canDelete?: boolean;
  onDelete?: () => void;
}) {
  const duration = formatDuration(item.durationSeconds);
  return (
    <article className={`flex min-w-0 flex-col overflow-hidden rounded-[var(--radius-lg)] border border-[var(--mopo-border)] bg-[var(--mopo-card-bg-start)] ${RAIL_CARD_CLASS}`}>
      <div className="relative aspect-video w-full overflow-hidden bg-black">
        {playing ? (
          <iframe
            src={`https://www.youtube.com/embed/${item.key}?autoplay=1`}
            title={item.title}
            className="h-full w-full"
            allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture"
            allowFullScreen
          />
        ) : (
          <>
            <img
              src={`https://i.ytimg.com/vi/${item.key}/hqdefault.jpg`}
              alt={item.title}
              loading="lazy"
              className="h-full w-full object-cover"
            />
            <button
              type="button"
              onClick={onPlay}
              aria-label={`Play ${item.title}`}
              className="absolute inset-0 flex items-center justify-center bg-black/30 transition-colors hover:bg-black/10"
            >
              <span className="flex h-12 w-12 items-center justify-center rounded-full bg-[var(--mopo-primary)] text-white shadow-lg">
                <Play className="ml-0.5 h-5 w-5 fill-current" />
              </span>
            </button>
            {duration && (
              <span className="absolute bottom-2 right-2 rounded bg-black/80 px-1.5 py-0.5 text-xs font-semibold text-white">
                {duration}
              </span>
            )}
          </>
        )}
      </div>
      <div className="flex min-w-0 flex-1 flex-col gap-2 p-3">
        <div className="flex flex-wrap items-center gap-1.5">
          <TypeBadge label={item.typeLabel} />
          {item.official && (
            <span className="rounded-full bg-[var(--mopo-accent)]/15 px-2 py-0.5 text-[11px] font-bold uppercase tracking-wide text-[var(--mopo-accent)]">
              Official
            </span>
          )}
          {item.verifiedActor && (
            <span className="inline-flex items-center gap-1 rounded-full bg-[var(--mopo-accent)]/15 px-2 py-0.5 text-[11px] font-bold text-[var(--mopo-accent)]">
              <BadgeCheck className="h-3 w-3" /> Verified actor
            </span>
          )}
          {/* BU-5: the studio who pasted this video (or an admin) can
              remove it from the movie page. TMDB official videos never
              show this (they carry no contentId). */}
          {canDelete && (
            <button
              type="button"
              onClick={onDelete}
              aria-label={`Remove ${item.title}`}
              title="Remove this video"
              className="ml-auto inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[11px] font-semibold text-red-300 hover:bg-red-500/10 hover:text-red-200"
            >
              <Trash2 className="h-3 w-3" /> Remove
            </button>
          )}
        </div>
        <a
          href={`https://www.youtube.com/watch?v=${item.key}`}
          target="_blank"
          rel="noopener noreferrer"
          className="line-clamp-2 min-w-0 text-sm font-semibold leading-snug hover:text-[var(--mopo-primary)] hover:underline"
        >
          {item.title}
        </a>
        <div className="mt-auto flex min-w-0 items-center justify-between gap-2 text-xs text-[var(--mopo-muted)]">
          <span className="min-w-0 truncate">{item.source ?? (item.official ? "Official" : "YouTube")}</span>
          <a
            href={`https://www.youtube.com/watch?v=${item.key}`}
            target="_blank"
            rel="noopener noreferrer"
            className="inline-flex shrink-0 items-center gap-1 font-semibold text-[var(--mopo-primary)] hover:underline"
          >
            Watch on YouTube <ExternalLink className="h-3 w-3" />
          </a>
        </div>
      </div>
    </article>
  );
}

/**
 * Instagram card via Meta's tokenless oEmbed (no token since June 15,
 * 2026; CORS-enabled; up to 1,000 req/hour). The endpoint no longer
 * returns author/thumbnail fields, so no preview card is built — the
 * returned embed HTML itself is rendered, with Instagram's embed.js
 * doing the work. Only public /p/, /reel/, /tv/ posts (the backend
 * enforces this on create). If oEmbed fails, fall back to a plain
 * "View on Instagram" link card — never a broken embed.
 */
function InstagramCard({
  item,
  canDelete,
  onDelete,
}: {
  item: Extract<UnifiedItem, { kind: "instagram" }>;
  canDelete?: boolean;
  onDelete?: () => void;
}) {
  const [html, setHtml] = useState<string | null>(null);
  const [failed, setFailed] = useState(false);
  const containerRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    let cancelled = false;
    fetch(
      `https://graph.facebook.com/v25.0/instagram_oembed?url=${encodeURIComponent(item.url)}`,
    )
      .then((res) => (res.ok ? res.json() : Promise.reject(new Error(`oEmbed ${res.status}`))))
      .then((data: { html?: string }) => {
        if (cancelled || !data.html) {
          if (!cancelled) setFailed(true);
          return;
        }
        setHtml(data.html);
      })
      .catch(() => {
        if (!cancelled) setFailed(true);
      });
    return () => {
      cancelled = true;
    };
  }, [item.url]);

  // Load Instagram's embed.js once, then process the injected blockquote.
  useEffect(() => {
    if (!html) return;
    const process = () => {
      (window as unknown as { instgrm?: { Embeds: { process: () => void } } }).instgrm?.Embeds?.process();
    };
    if (typeof document !== "undefined" && !document.querySelector('script[src="https://www.instagram.com/embed.js"]')) {
      const script = document.createElement("script");
      script.src = "https://www.instagram.com/embed.js";
      script.async = true;
      script.onload = process;
      document.body.appendChild(script);
    } else {
      process();
    }
  }, [html]);

  if (failed || !html) {
    if (!html && !failed) return null; // still loading — don't flash a broken card
    return (
      <article className={`flex min-w-0 flex-col overflow-hidden rounded-[var(--radius-lg)] border border-[var(--mopo-border)] bg-[var(--mopo-card-bg-start)] p-4 ${RAIL_CARD_CLASS}`}>
        <div className="flex flex-wrap items-center gap-1.5">
          <TypeBadge label={item.typeLabel} />
          {item.verifiedActor && (
            <span className="inline-flex items-center gap-1 rounded-full bg-[var(--mopo-accent)]/15 px-2 py-0.5 text-[11px] font-bold text-[var(--mopo-accent)]">
              <BadgeCheck className="h-3 w-3" /> Verified actor
            </span>
          )}
          {/* BU-5: owner/admin remove, same as the YouTube card. */}
          {canDelete && (
            <button
              type="button"
              onClick={onDelete}
              aria-label={`Remove ${item.title}`}
              title="Remove this post"
              className="ml-auto inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[11px] font-semibold text-red-300 hover:bg-red-500/10 hover:text-red-200"
            >
              <Trash2 className="h-3 w-3" /> Remove
            </button>
          )}
        </div>
        <p className="mt-3 line-clamp-2 text-sm font-semibold leading-snug">{item.title}</p>
        <a
          href={item.url}
          target="_blank"
          rel="noopener noreferrer"
          className="mt-auto inline-flex items-center gap-1.5 pt-3 text-sm font-semibold text-[var(--mopo-primary)] hover:underline"
        >
          <Instagram className="h-4 w-4" /> View on Instagram <ExternalLink className="h-3 w-3" />
        </a>
      </article>
    );
  }

  return (
    <article className={`min-w-0 overflow-hidden rounded-[var(--radius-lg)] border border-[var(--mopo-border)] bg-[var(--mopo-card-bg-start)] ${RAIL_CARD_CLASS}`}>
      <div className="flex flex-wrap items-center gap-1.5 px-3 pt-3">
        <TypeBadge label={item.typeLabel} />
        {item.verifiedActor && (
          <span className="inline-flex items-center gap-1 rounded-full bg-[var(--mopo-accent)]/15 px-2 py-0.5 text-[11px] font-bold text-[var(--mopo-accent)]">
            <BadgeCheck className="h-3 w-3" /> Verified actor
          </span>
        )}
        {/* BU-5: owner/admin remove, same as the YouTube card. */}
        {canDelete && (
          <button
            type="button"
            onClick={onDelete}
            aria-label={`Remove ${item.title}`}
            title="Remove this post"
            className="ml-auto inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[11px] font-semibold text-red-300 hover:bg-red-500/10 hover:text-red-200"
          >
            <Trash2 className="h-3 w-3" /> Remove
          </button>
        )}
      </div>
      {/* Instagram's embed HTML (blockquote + script hook). The iframe it
          builds plays inline in the card; the embed links out to Instagram. */}
      <div ref={containerRef} className="min-w-0 [&_blockquote]:m-0 [&_blockquote]:min-w-0 [&_iframe]:max-w-full" dangerouslySetInnerHTML={{ __html: html }} />
    </article>
  );
}

export default function MovieVideosSection({ movieId }: { movieId: string }) {
  const [playingKey, setPlayingKey] = useState<string | null>(null);
  const [deleteError, setDeleteError] = useState<string | null>(null);
  // Horizontal rail: swipe/scroll right on phones, arrow buttons on
  // desktop. Before this the section was a vertical grid, so a movie
  // with many videos (RRR: 10+ on TMDB) buried them down the page and
  // a movie with one video showed a single full-width card with no
  // hint of anything else.
  const railRef = useRef<HTMLDivElement>(null);
  const scrollRail = (dir: 1 | -1) => {
    railRef.current?.scrollBy({ left: dir * 360, behavior: "smooth" });
  };
  // BU-5: the section had a Remove button but no way to add a video, so
  // no studio could ever create owner content to remove. Add-video form
  // state (B2B_USER / ADMIN only — fans and anonymous visitors never see
  // the button, so there is no dead control and no login bounce).
  const [showAddForm, setShowAddForm] = useState(false);
  const [addType, setAddType] = useState<string>("TRAILER");
  const [addTitle, setAddTitle] = useState("");
  const [addUrl, setAddUrl] = useState("");
  const [addError, setAddError] = useState<string | null>(null);
  const queryClient = useQueryClient();
  const user = useAuthStore((s) => s.user);
  // N5: gate on `hydrated` — before hydration the session is unknown, so
  // owner controls must not read as absent for the owner.
  const hydrated = useAuthStore((s) => s.hydrated);
  const canAddVideo = hydrated && user != null && (user.role === "B2B_USER" || user.role === "ADMIN");

  // Public reads only — publicGet never redirects to login and returns
  // null on any failure, which degrades to "no videos" here.
  const { data: videosData, isLoading: videosLoading } = useQuery({
    queryKey: ["movie-videos", movieId],
    queryFn: () => publicGet<ApiResponse<TmdbVideo[]>>(`/api/v1/movies/${movieId}/videos`),
  });
  const { data: contentData, isLoading: contentLoading } = useQuery({
    queryKey: ["movie-content", movieId],
    queryFn: () => publicGet<ApiResponse<MovieContent[]>>(`/api/v1/movies/${movieId}/content`),
  });

  // BU-5: the studio who pasted a video (or an admin) can remove it via
  // DELETE /api/v1/b2b/content/{id}. TMDB official videos carry no
  // contentId and never show the button.
  const deleteMutation = useMutation({
    mutationFn: (contentId: number) => api.delete(`/api/v1/b2b/content/${contentId}`),
    onSuccess: () => {
      setDeleteError(null);
      queryClient.invalidateQueries({ queryKey: ["movie-content", movieId] });
    },
    onError: (e: Error) => setDeleteError(e.message || "Could not remove that video."),
  });
  const canDeleteFor = (item: UnifiedItem) =>
    hydrated &&
    user != null &&
    item.contentId != null &&
    (user.id === item.addedById || user.role === "ADMIN");
  const handleDelete = (item: UnifiedItem) => {
    if (item.contentId == null) return;
    if (window.confirm("Remove this video from the movie page?")) {
      deleteMutation.mutate(item.contentId);
    }
  };

  // BU-5: add a video/interview link for this movie (studio/admin only).
  const addContentMutation = useMutation({
    mutationFn: () =>
      api.post<ApiResponse<MovieContent>>(`/api/v1/b2b/movies/${movieId}/content`, {
        type: addType,
        title: addTitle.trim(),
        url: addUrl.trim(),
      }),
    onSuccess: () => {
      setAddError(null);
      setAddTitle("");
      setAddUrl("");
      setShowAddForm(false);
      queryClient.invalidateQueries({ queryKey: ["movie-content", movieId] });
    },
    onError: (e: Error) => setAddError(e.message || "Could not add that video."),
  });

  const items = mergeItems(videosData?.data ?? [], contentData?.data ?? []);

  // Section only exists when the movie has videos/content — or when the
  // signed-in viewer is a studio/admin who can add the first one. While
  // the queries are still in flight with no data yet, render nothing (no
  // placeholder cards, no broken section, no flash of "No videos yet").
  // A movie with zero videos must still show the Add Video button, or a
  // studio could never add the first video (BU-5).
  const stillLoading = videosLoading || contentLoading;
  if (items.length === 0 && (!canAddVideo || stillLoading)) return null;

  return (
    <motion.section
      initial={{ opacity: 0, y: 10 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ delay: 0.25 }}
      aria-label="Videos and interviews"
    >
      <div className="mb-4 flex flex-wrap items-center gap-3">
        <h2 className="flex items-center gap-2 text-xl font-bold">
          <Video className="h-5 w-5 text-[var(--mopo-primary)]" /> Videos &amp; interviews
        </h2>
        {items.length > 0 && (
          <span className="text-sm text-[var(--mopo-muted)]">
            {items.length} {items.length === 1 ? "video" : "videos"}
          </span>
        )}
        {items.length > 1 && (
          <span className="ml-auto hidden gap-1 sm:inline-flex">
            <Button
              size="sm"
              variant="secondary"
              aria-label="Scroll videos left"
              onClick={() => scrollRail(-1)}
              className="px-2"
            >
              <ChevronLeft className="h-4 w-4" />
            </Button>
            <Button
              size="sm"
              variant="secondary"
              aria-label="Scroll videos right"
              onClick={() => scrollRail(1)}
              className="px-2"
            >
              <ChevronRight className="h-4 w-4" />
            </Button>
          </span>
        )}
        {canAddVideo && (
          <Button
            size="sm"
            variant="secondary"
            className="gap-1.5"
            onClick={() => setShowAddForm((v) => !v)}
          >
            {showAddForm ? (
              <>
                <X className="h-4 w-4" /> Close
              </>
            ) : (
              <>
                <Plus className="h-4 w-4" /> Add Video
              </>
            )}
          </Button>
        )}
      </div>
      {canAddVideo && showAddForm && (
        <div className="mb-4 space-y-3 rounded-[var(--radius-lg)] border border-[var(--mopo-border)] bg-[var(--mopo-card-bg-start)] p-4">
          <div className="grid gap-3 sm:grid-cols-[160px_1fr]">
            <select
              value={addType}
              onChange={(e) => setAddType(e.target.value)}
              aria-label="Video type"
              className="h-10 rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] px-3 text-sm text-white focus:outline-none focus:ring-1 focus:ring-[var(--mopo-primary)]"
            >
              {CONTENT_TYPES.map((t) => (
                <option key={t} value={t}>
                  {typeLabel(t)}
                </option>
              ))}
            </select>
            <Input
              placeholder="Title — e.g. Official Trailer"
              value={addTitle}
              onChange={(e) => setAddTitle(e.target.value)}
            />
          </div>
          <Input
            placeholder="Video link — YouTube or Instagram URL"
            value={addUrl}
            onChange={(e) => setAddUrl(e.target.value)}
            inputMode="url"
          />
          {addError && (
            <p role="alert" className="rounded-[var(--radius-md)] border border-red-500/30 bg-red-500/5 px-3 py-2 text-sm text-red-300">
              {addError}
            </p>
          )}
          <div className="flex gap-2">
            <Button
              onClick={() => addContentMutation.mutate()}
              disabled={!addTitle.trim() || !addUrl.trim() || addContentMutation.isPending}
              loading={addContentMutation.isPending}
            >
              Add video
            </Button>
            <Button variant="ghost" onClick={() => setShowAddForm(false)}>
              Cancel
            </Button>
          </div>
        </div>
      )}
      {deleteError && (
        <p role="alert" className="mb-4 rounded-[var(--radius-md)] border border-red-500/30 bg-red-500/5 px-3 py-2 text-sm text-red-300">
          {deleteError}
        </p>
      )}
      {items.length === 0 ? (
        <p className="text-sm text-[var(--mopo-muted)]">
          No videos yet — add the first one above.
        </p>
      ) : (
      <div
        ref={railRef}
        data-testid="videos-rail"
        className="flex snap-x snap-mandatory gap-4 overflow-x-auto pb-2 [scrollbar-width:thin]"
      >
        {items.map((item) =>
          item.kind === "youtube" ? (
            <YouTubeCard
              key={`yt-${item.key}`}
              item={item}
              playing={playingKey === item.key}
              onPlay={() => setPlayingKey(item.key)}
              canDelete={canDeleteFor(item)}
              onDelete={() => handleDelete(item)}
            />
          ) : (
            <InstagramCard
              key={`ig-${item.url}`}
              item={item}
              canDelete={canDeleteFor(item)}
              onDelete={() => handleDelete(item)}
            />
          ),
        )}
      </div>
      )}
    </motion.section>
  );
}
