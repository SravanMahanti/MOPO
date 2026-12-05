"use client";

import { useMemo, useState } from "react";
import Link from "next/link";
import { useQuery } from "@tanstack/react-query";
import { Clapperboard, Gift, Radio, Calendar } from "lucide-react";
import { publicGet } from "@/lib/api";
import type {
  ApiResponse,
  Campaign,
  LiveEvent,
  Promotion,
} from "@/lib/types";
import { CampaignCard } from "@/components/campaign-card";

type Filter = "all" | "giveaways" | "trailers" | "interviews" | "events";

const FILTERS: { key: Filter; label: string }[] = [
  { key: "all", label: "All" },
  { key: "giveaways", label: "Giveaways" },
  { key: "trailers", label: "Trailers" },
  { key: "interviews", label: "Interviews" },
  { key: "events", label: "Events" },
];

/**
 * P4 — homepage "Promotions running" feed with real filter tabs.
 *
 * Data sources (all public, fetched with publicGet — anonymous visitors
 * never bounce to login):
 *   - Promotions: GET /api/v1/promotions/public (supports ?type=; the
 *     PromotionDto now carries movieId, movieTitle, type, published).
 *   - Giveaways: GET /api/v1/campaigns (liveCampaigns).
 *   - Live events: GET /api/v1/live-events.
 * Filtering is client-side over the merged feed. A filter with nothing in
 * it shows an honest empty state — never sample/fake cards.
 */

function typeLabel(raw?: string | null): string {
  if (!raw) return "Promotion";
  const normalized = raw.replace(/_/g, " ").toLowerCase();
  if (normalized === "tv appearance") return "TV";
  if (normalized === "instagram post") return "Post";
  if (normalized === "instagram reel") return "Reel";
  return normalized.replace(/\b\w/g, (c) => c.toUpperCase());
}

function PromotionCard({ promo }: { promo: Promotion }) {
  const href = promo.movieId ? `/b2c/movies/${promo.movieId}` : "#promotions";
  const inner = (
    <>
      <div className="relative aspect-video w-full overflow-hidden bg-[#1A1A1A]">
        {promo.imageUrl ? (
          <img
            src={promo.imageUrl}
            alt={promo.title}
            loading="lazy"
            className="h-full w-full object-cover object-top transition-transform duration-300 group-hover:scale-105"
          />
        ) : (
          <div className="flex h-full w-full items-center justify-center">
            <Clapperboard className="h-8 w-8 text-[#A8A29A]" />
          </div>
        )}
        <span className="absolute left-3 top-3 rounded-full bg-black/70 px-2 py-0.5 text-[11px] font-semibold uppercase tracking-wide text-[#E8B84B]">
          {typeLabel(promo.type)}
        </span>
      </div>
      <div className="p-4">
        <h3 className="font-semibold text-[#F5F1E8] group-hover:text-[#E50914]">{promo.title}</h3>
        {promo.description && (
          <p className="mt-1 line-clamp-2 text-sm text-[#A8A29A]">{promo.description}</p>
        )}
        {promo.movieTitle && (
          <p className="mt-1 text-xs font-medium uppercase tracking-wide text-[#E8B84B]">
            {promo.movieTitle}
          </p>
        )}
        {promo.ownerName && (
          <p className="mt-1 text-xs text-[#A8A29A]">by {promo.ownerName}</p>
        )}
      </div>
    </>
  );
  const cls =
    "group overflow-hidden rounded-2xl border border-[#2A2A2A] bg-[#141414] transition-colors hover:border-[#E50914]";
  return promo.movieId ? (
    <Link href={href} className={cls}>
      {inner}
    </Link>
  ) : (
    <article className={cls}>{inner}</article>
  );
}

function LiveEventMiniCard({ event }: { event: LiveEvent }) {
  const isLive = event.status === "LIVE";
  const inner = (
    <>
      <div className="relative aspect-video w-full overflow-hidden bg-black">
        {event.youtubeKey ? (
          <img
            src={`https://i.ytimg.com/vi/${event.youtubeKey}/hqdefault.jpg`}
            alt={event.title}
            loading="lazy"
            className="h-full w-full object-cover"
          />
        ) : (
          <div className="flex h-full w-full items-center justify-center bg-gradient-to-br from-[#E50914]/30 to-[#141414]">
            <Radio className="h-8 w-8 text-[#F5F1E8]/60" />
          </div>
        )}
        {isLive ? (
          <span className="absolute left-3 top-3 inline-flex items-center gap-1.5 rounded-full bg-[#E50914] px-2.5 py-1 text-[11px] font-bold uppercase tracking-wide text-white">
            <span className="h-2 w-2 animate-pulse rounded-full bg-white" /> Live now
          </span>
        ) : (
          <span className="absolute left-3 top-3 rounded-full bg-black/70 px-2 py-0.5 text-[11px] font-semibold uppercase tracking-wide text-[#E8B84B]">
            Event
          </span>
        )}
      </div>
      <div className="p-4">
        <h3 className="font-semibold text-[#F5F1E8] group-hover:text-[#E50914]">{event.title}</h3>
        {event.movieTitle && (
          <p className="mt-1 text-xs font-medium uppercase tracking-wide text-[#E8B84B]">
            {event.movieTitle}
          </p>
        )}
        {event.scheduledAt && !isLive && (
          <p className="mt-1 inline-flex items-center gap-1 text-sm text-[#A8A29A]">
            <Calendar className="h-3.5 w-3.5" />
            {new Date(event.scheduledAt).toLocaleDateString(undefined, {
              weekday: "short",
              month: "short",
              day: "numeric",
            })}
            {" · "}
            {new Date(event.scheduledAt).toLocaleTimeString(undefined, {
              hour: "numeric",
              minute: "2-digit",
            })}
          </p>
        )}
        {event.venue && <p className="mt-1 text-sm text-[#A8A29A]">{event.venue}</p>}
      </div>
    </>
  );
  const cls =
    "group overflow-hidden rounded-2xl border border-[#2A2A2A] bg-[#141414] transition-colors hover:border-[#E50914]";
  return event.movieId ? (
    <Link href={`/b2c/movies/${event.movieId}`} className={cls}>
      {inner}
    </Link>
  ) : (
    <article className={cls}>{inner}</article>
  );
}

const EMPTY_COPY: Record<Exclude<Filter, "all">, string> = {
  giveaways: "No giveaways running right now — check back soon, or follow a movie to hear when one drops.",
  trailers: "No trailer promotions running right now.",
  interviews: "No interview promotions running right now.",
  events: "No live events scheduled right now.",
};

export function PromotionsFeed() {
  const [filter, setFilter] = useState<Filter>("all");

  const { data: promosData, isLoading: promosLoading } = useQuery({
    queryKey: ["promotions-public"],
    queryFn: () => publicGet<ApiResponse<Promotion[]>>("/api/v1/promotions/public"),
  });
  const { data: campaignsData, isLoading: campaignsLoading } = useQuery({
    queryKey: ["campaigns-live"],
    queryFn: () =>
      publicGet<ApiResponse<{ liveCampaigns: Campaign[]; allCampaigns: Campaign[] }>>(
        "/api/v1/campaigns",
      ),
  });
  const { data: eventsData, isLoading: eventsLoading } = useQuery({
    queryKey: ["live-events-all"],
    queryFn: () => publicGet<ApiResponse<LiveEvent[]>>("/api/v1/live-events"),
  });

  const loading = promosLoading || campaignsLoading || eventsLoading;
  const promotions = promosData?.data ?? [];
  const campaigns = campaignsData?.data?.liveCampaigns ?? [];
  const events = eventsData?.data ?? [];

  const counts = useMemo(
    () => ({
      all: promotions.length + campaigns.length + events.length,
      giveaways: campaigns.length,
      trailers: promotions.filter((p) => p.type === "TRAILER" || p.type === "TEASER").length,
      interviews: promotions.filter((p) => p.type === "INTERVIEW").length,
      events: events.length,
    }),
    [promotions, campaigns, events],
  );

  const showPromos =
    filter === "all" || filter === "trailers" || filter === "interviews";
  const visiblePromos = promotions.filter((p) => {
    if (filter === "all") return true;
    if (filter === "trailers") return p.type === "TRAILER" || p.type === "TEASER";
    if (filter === "interviews") return p.type === "INTERVIEW";
    return false;
  });
  const visibleCampaigns = filter === "all" || filter === "giveaways" ? campaigns : [];
  const visibleEvents = filter === "all" || filter === "events" ? events : [];
  const totalVisible =
    visiblePromos.length + visibleCampaigns.length + visibleEvents.length;

  return (
    <div>
      {/* Filter tabs */}
      <div className="mt-6 flex flex-wrap gap-2" role="tablist" aria-label="Filter promotions">
        {FILTERS.map((f) => (
          <button
            key={f.key}
            type="button"
            role="tab"
            aria-selected={filter === f.key}
            onClick={() => setFilter(f.key)}
            className={`rounded-full px-4 py-2 text-sm font-semibold transition-colors ${
              filter === f.key
                ? "bg-[#E50914] text-white"
                : "border border-[#2A2A2A] bg-[#141414] text-[#A8A29A] hover:border-[#E50914] hover:text-[#F5F1E8]"
            }`}
          >
            {f.label}
            <span className="ml-1.5 text-xs opacity-70">{counts[f.key]}</span>
          </button>
        ))}
      </div>

      {loading ? (
        <div className="mt-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {[0, 1, 2].map((i) => (
            <div key={i} className="animate-pulse rounded-2xl border border-[#2A2A2A] bg-[#141414] p-4">
              <div className="aspect-video w-full rounded-xl bg-[#1A1A1A]" />
              <div className="mt-3 h-5 w-3/4 rounded bg-[#1A1A1A]" />
              <div className="mt-2 h-4 w-1/2 rounded bg-[#1A1A1A]" />
            </div>
          ))}
        </div>
      ) : totalVisible === 0 ? (
        <div className="mt-6 rounded-2xl border border-[#2A2A2A] bg-[#141414] p-6 text-sm leading-relaxed text-[#A8A29A]">
          {filter === "all" ? (
            <>
              <span className="inline-flex items-center gap-2 font-semibold text-[#F5F1E8]">
                <Gift className="h-4 w-4 text-[#E8B84B]" /> No promotions running right now
              </span>
              <p className="mt-2">
                No giveaways, trailers, interviews or live events are running
                at the moment — check back soon.
              </p>
            </>
          ) : (
            EMPTY_COPY[filter]
          )}
        </div>
      ) : (
        <div className="mt-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {showPromos && visiblePromos.map((p) => <PromotionCard key={`promo-${p.id}`} promo={p} />)}
          {visibleCampaigns.map((c) => (
            <CampaignCard key={`campaign-${c.id}`} campaign={c} />
          ))}
          {visibleEvents.map((e) => (
            <LiveEventMiniCard key={`event-${e.id}`} event={e} />
          ))}
        </div>
      )}
    </div>
  );
}
