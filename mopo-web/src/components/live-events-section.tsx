"use client";

import { useEffect, useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { Calendar, MapPin, Play, ExternalLink, Radio } from "lucide-react";
import { publicGet } from "@/lib/api";
import type { ApiResponse, LiveEvent } from "@/lib/types";

/**
 * Step 5 — live-event cards. GET /api/v1/live-events (optionally
 * ?movieId=). Public read via publicGet — anonymous visitors never bounce
 * to login. Renders nothing when there are no events (honest empty state
 * lives with the caller, not as a fake card).
 *
 * - Countdown to scheduledAt, ticking every 30s.
 * - LIVE NOW badge when status is LIVE.
 * - YouTube events play inline in the card; Instagram Live links out only.
 */

function useNow(tickMs = 30_000): number {
  const [now, setNow] = useState(() => Date.now());
  useEffect(() => {
    const t = window.setInterval(() => setNow(Date.now()), tickMs);
    return () => window.clearInterval(t);
  }, [tickMs]);
  return now;
}

function formatCountdown(targetMs: number, nowMs: number): string {
  const diff = targetMs - nowMs;
  if (diff <= 0) return "Starting soon";
  const totalMinutes = Math.floor(diff / 60_000);
  const days = Math.floor(totalMinutes / 1440);
  const hours = Math.floor((totalMinutes % 1440) / 60);
  const minutes = totalMinutes % 60;
  if (days > 0) return `Starts in ${days}d ${hours}h`;
  if (hours > 0) return `Starts in ${hours}h ${minutes}m`;
  return `Starts in ${minutes}m`;
}

function kindLabel(kind: string): string {
  return kind.replace(/_/g, " ").toLowerCase().replace(/\b\w/g, (c) => c.toUpperCase());
}

function LiveEventCard({ event, nowMs }: { event: LiveEvent; nowMs: number }) {
  const [playing, setPlaying] = useState(false);
  const isLive = event.status === "LIVE";
  const scheduledMs = event.scheduledAt ? new Date(event.scheduledAt).getTime() : null;
  const countdown =
    !isLive && scheduledMs ? formatCountdown(scheduledMs, nowMs) : null;

  return (
    <article className="flex min-w-0 flex-col overflow-hidden rounded-2xl border border-[#2A2A2A] bg-[#141414]">
      <div className="relative aspect-video w-full overflow-hidden bg-black">
        {playing && event.youtubeKey ? (
          <iframe
            src={`https://www.youtube.com/embed/${event.youtubeKey}?autoplay=1`}
            title={event.title}
            className="h-full w-full"
            allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture"
            allowFullScreen
          />
        ) : event.youtubeKey ? (
          <>
            <img
              src={`https://i.ytimg.com/vi/${event.youtubeKey}/hqdefault.jpg`}
              alt={event.title}
              loading="lazy"
              className="h-full w-full object-cover"
            />
            <button
              type="button"
              onClick={() => setPlaying(true)}
              aria-label={`Watch ${event.title}`}
              className="absolute inset-0 flex items-center justify-center bg-black/30 transition-colors hover:bg-black/10"
            >
              <span className="flex h-12 w-12 items-center justify-center rounded-full bg-[#E50914] text-white shadow-lg">
                <Play className="ml-0.5 h-5 w-5 fill-current" />
              </span>
            </button>
          </>
        ) : (
          <div className="flex h-full w-full items-center justify-center bg-gradient-to-br from-[#E50914]/30 to-[#141414]">
            <Radio className="h-10 w-10 text-[#F5F1E8]/60" />
          </div>
        )}
        {isLive ? (
          <span className="absolute left-3 top-3 inline-flex items-center gap-1.5 rounded-full bg-[#E50914] px-2.5 py-1 text-[11px] font-bold uppercase tracking-wide text-white">
            <span className="h-2 w-2 animate-pulse rounded-full bg-white" /> Live now
          </span>
        ) : (
          <span className="absolute left-3 top-3 rounded-full bg-black/70 px-2 py-0.5 text-[11px] font-semibold uppercase tracking-wide text-[#E8B84B]">
            {kindLabel(event.kind)}
          </span>
        )}
      </div>
      <div className="flex min-w-0 flex-1 flex-col gap-1.5 p-4">
        <h3 className="text-sm font-semibold leading-snug text-[#F5F1E8]">{event.title}</h3>
        {event.movieTitle && (
          <p className="text-xs font-medium uppercase tracking-wide text-[#E8B84B]">
            {event.movieTitle}
          </p>
        )}
        <div className="mt-auto flex flex-wrap items-center gap-x-3 gap-y-1 pt-1 text-xs text-[#A8A29A]">
          {countdown && (
            <span className="inline-flex items-center gap-1">
              <Calendar className="h-3.5 w-3.5" /> {countdown}
            </span>
          )}
          {scheduledMs && (
            <span>
              {new Date(scheduledMs).toLocaleDateString(undefined, {
                weekday: "short",
                month: "short",
                day: "numeric",
              })}
              {" · "}
              {new Date(scheduledMs).toLocaleTimeString(undefined, {
                hour: "numeric",
                minute: "2-digit",
              })}
            </span>
          )}
          {event.venue && (
            <span className="inline-flex items-center gap-1">
              <MapPin className="h-3.5 w-3.5" /> {event.venue}
            </span>
          )}
        </div>
        {event.url && !event.youtubeKey && (
          <a
            href={event.url}
            target="_blank"
            rel="noopener noreferrer"
            className="mt-2 inline-flex items-center gap-1 text-sm font-semibold text-[#E50914] hover:underline"
          >
            {event.platform === "INSTAGRAM" ? "Watch on Instagram Live" : "Open event"}{" "}
            <ExternalLink className="h-3.5 w-3.5" />
          </a>
        )}
        {event.url && event.youtubeKey && (
          <a
            href={event.url}
            target="_blank"
            rel="noopener noreferrer"
            className="mt-2 inline-flex items-center gap-1 text-xs font-semibold text-[#A8A29A] hover:text-[#F5F1E8] hover:underline"
          >
            Watch on YouTube <ExternalLink className="h-3 w-3" />
          </a>
        )}
      </div>
    </article>
  );
}

export function LiveEventsSection({
  movieId,
  title = "Live & upcoming events",
}: {
  movieId?: number | string;
  title?: string;
}) {
  const nowMs = useNow();
  const { data } = useQuery({
    queryKey: ["live-events", movieId ?? "all"],
    queryFn: () =>
      publicGet<ApiResponse<LiveEvent[]>>(
        "/api/v1/live-events",
        movieId ? { movieId } : undefined,
      ),
  });

  const events = data?.data ?? [];
  // No events anywhere yet: render nothing — the caller shows its own
  // honest empty state (or nothing at all) instead of a fake card.
  if (events.length === 0) return null;

  return (
    <section aria-label={title}>
      <h2 className="font-bebas text-4xl tracking-wide text-[#F5F1E8] md:text-5xl">{title}</h2>
      <div className="mt-2 h-1 w-16 rounded-full bg-[#E50914]" />
      <div className="mt-6 grid grid-cols-1 gap-4 min-[480px]:grid-cols-2 lg:grid-cols-3">
        {events.map((e) => (
          <LiveEventCard key={e.id} event={e} nowMs={nowMs} />
        ))}
      </div>
    </section>
  );
}

/** Detail-page variant using the site's light theme tokens. */
export function LiveEventsSectionThemed({ movieId }: { movieId: string }) {
  const nowMs = useNow();
  const { data } = useQuery({
    queryKey: ["live-events", movieId],
    queryFn: () =>
      publicGet<ApiResponse<LiveEvent[]>>("/api/v1/live-events", { movieId }),
  });
  const events = data?.data ?? [];
  if (events.length === 0) return null;

  return (
    <section aria-label="Live and upcoming events">
      <h2 className="mb-4 flex items-center gap-2 text-xl font-bold">
        <Radio className="h-5 w-5 text-[var(--mopo-primary)]" /> Live &amp; upcoming events
      </h2>
      <div className="grid grid-cols-1 gap-4 min-[480px]:grid-cols-2 lg:grid-cols-3">
        {events.map((e) => {
          const isLive = e.status === "LIVE";
          const scheduledMs = e.scheduledAt ? new Date(e.scheduledAt).getTime() : null;
          const countdown = !isLive && scheduledMs ? formatCountdown(scheduledMs, nowMs) : null;
          return (
            <article
              key={e.id}
              className="flex min-w-0 flex-col overflow-hidden rounded-[var(--radius-lg)] border border-[var(--mopo-border)] bg-[var(--mopo-card-bg-start)]"
            >
              <div className="relative aspect-video w-full overflow-hidden bg-black">
                {e.youtubeKey ? (
                  <>
                    <img
                      src={`https://i.ytimg.com/vi/${e.youtubeKey}/hqdefault.jpg`}
                      alt={e.title}
                      loading="lazy"
                      className="h-full w-full object-cover"
                    />
                    <a
                      href={`https://www.youtube.com/watch?v=${e.youtubeKey}`}
                      target="_blank"
                      rel="noopener noreferrer"
                      aria-label={`Watch ${e.title} on YouTube`}
                      className="absolute inset-0 flex items-center justify-center bg-black/30 transition-colors hover:bg-black/10"
                    >
                      <span className="flex h-12 w-12 items-center justify-center rounded-full bg-[var(--mopo-primary)] text-white shadow-lg">
                        <Play className="ml-0.5 h-5 w-5 fill-current" />
                      </span>
                    </a>
                  </>
                ) : (
                  <div className="flex h-full w-full items-center justify-center bg-gradient-to-br from-[var(--mopo-primary)]/30 to-[var(--mopo-card-bg-start)]">
                    <Radio className="h-10 w-10 opacity-60" />
                  </div>
                )}
                {isLive ? (
                  <span className="absolute left-3 top-3 inline-flex items-center gap-1.5 rounded-full bg-[#E50914] px-2.5 py-1 text-[11px] font-bold uppercase tracking-wide text-white">
                    <span className="h-2 w-2 animate-pulse rounded-full bg-white" /> Live now
                  </span>
                ) : (
                  <span className="absolute left-3 top-3 rounded-full bg-black/70 px-2 py-0.5 text-[11px] font-semibold uppercase tracking-wide text-[#E8B84B]">
                    {kindLabel(e.kind)}
                  </span>
                )}
              </div>
              <div className="flex min-w-0 flex-1 flex-col gap-1.5 p-3">
                <p className="text-sm font-semibold leading-snug">{e.title}</p>
                <div className="mt-auto flex flex-wrap items-center gap-x-3 gap-y-1 pt-1 text-xs text-[var(--mopo-muted)]">
                  {countdown && (
                    <span className="inline-flex items-center gap-1">
                      <Calendar className="h-3.5 w-3.5" /> {countdown}
                    </span>
                  )}
                  {scheduledMs && (
                    <span>
                      {new Date(scheduledMs).toLocaleDateString(undefined, {
                        weekday: "short",
                        month: "short",
                        day: "numeric",
                      })}
                      {" · "}
                      {new Date(scheduledMs).toLocaleTimeString(undefined, {
                        hour: "numeric",
                        minute: "2-digit",
                      })}
                    </span>
                  )}
                  {e.venue && (
                    <span className="inline-flex items-center gap-1">
                      <MapPin className="h-3.5 w-3.5" /> {e.venue}
                    </span>
                  )}
                </div>
                {e.url && !e.youtubeKey && (
                  <a
                    href={e.url}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="mt-2 inline-flex items-center gap-1 text-sm font-semibold text-[var(--mopo-primary)] hover:underline"
                  >
                    {e.platform === "INSTAGRAM" ? "Watch on Instagram Live" : "Open event"}{" "}
                    <ExternalLink className="h-3.5 w-3.5" />
                  </a>
                )}
              </div>
            </article>
          );
        })}
      </div>
    </section>
  );
}
