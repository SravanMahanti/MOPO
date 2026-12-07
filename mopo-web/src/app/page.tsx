"use client";

import { useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { Play, Info, Star, Bell, BellRing, Clapperboard, ArrowRight, ChevronLeft, ChevronRight } from "lucide-react";
import { motion, AnimatePresence } from "framer-motion";
import { SiteNav } from "@/components/site-nav";
import { SiteFooter } from "@/components/site-footer";
import { PromotionsFeed } from "@/components/promotions-feed";
import { MostPopularRail } from "@/components/most-popular-rail";
import { LiveEventsSection } from "@/components/live-events-section";
import { OttReleasesTeaser } from "@/components/ott-releases-teaser";
import { fetchHeroMovie, fetchTeluguBuckets, formatReleaseDate, type TeluguBuckets } from "@/lib/telugu-movies";
import type { Movie, ApiResponse } from "@/lib/types";
import { api } from "@/lib/api";
import { useAuthStore } from "@/stores/auth-store";
import { Skeleton } from "@/components/ui/skeleton";

/* ------------------------------------------------------------------ */
/* Sample content — clearly badged. No real promotions or Movie Lover  */
/* reviews exist yet, so these are labelled samples, never presented   */
/* as real. Studio names are not invented.                            */
/* ------------------------------------------------------------------ */

const SAMPLE_REVIEWS = [
  {
    movie: "RRR",
    // CO-4: site-wide rating scale is 1–10 (movie pages rate out of 10),
    // so samples are out of 10 too — 5/5 → 10, 4/5 → 8.
    stars: 10,
    text: "Three hours that fly by. The interval block alone is worth the ticket — this is why the big screen still matters.",
  },
  {
    movie: "Kalki 2898-AD",
    stars: 10,
    text: "A big swing for Telugu cinema. The world-building is on another level, and the climax genuinely lands.",
  },
  {
    movie: "Aakasamlo Oka Tara",
    stars: 8,
    text: "Quiet, warm and beautifully shot. Not a loud film — the kind you keep thinking about the next day.",
  },
];

function SectionLabel({ children }: { children: React.ReactNode }) {
  return (
    <h2 className="font-bebas text-4xl tracking-wide text-[#F5F1E8] md:text-5xl">
      {children}
    </h2>
  );
}

function SectionRule() {
  return <div className="mt-2 h-1 w-16 rounded-full bg-[#E50914]" />;
}

function MoviePosterCard({ movie, status }: { movie: Movie; status?: string }) {
  return (
    <Link href={`/b2c/movies/${movie.id}`} className="group min-w-0">
      <div className="relative aspect-[2/3] w-full overflow-hidden rounded-xl bg-[#1A1A1A]">
        {movie.posterUrl ? (
          <img
            src={movie.posterUrl}
            alt={movie.title}
            loading="lazy"
            className="h-full w-full object-cover transition-transform duration-300 group-hover:scale-105"
          />
        ) : (
          <div className="flex h-full w-full flex-col items-center justify-center gap-2 p-3 text-center">
            <Clapperboard className="h-8 w-8 text-[#A8A29A]" />
            <span className="text-xs text-[#A8A29A]">Poster coming soon</span>
          </div>
        )}
        {movie.tmdbRating ? (
          <div className="absolute right-2 top-2 flex items-center gap-1 rounded-full bg-black/70 px-2 py-0.5 text-xs font-semibold text-[#E8B84B]">
            <Star className="h-3 w-3 fill-[#E8B84B]" /> {movie.tmdbRating.toFixed(1)}
          </div>
        ) : null}
      </div>
      <p className="mt-2 truncate text-sm font-semibold text-[#F5F1E8] group-hover:text-[#E50914]">
        {movie.title}
      </p>
      <p className="mt-0.5 truncate text-xs text-[#A8A29A]">
        {status ?? (movie.releaseDate ? formatReleaseDate(movie.releaseDate) : "Date TBA")}
      </p>
    </Link>
  );
}

function MovieRowSkeleton({ count = 6 }: { count?: number }) {
  return (
    <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6">
      {Array.from({ length: count }).map((_, i) => (
        <div key={i}>
          <Skeleton className="aspect-[2/3] w-full rounded-xl" />
          <Skeleton className="mt-2 h-4 w-3/4" />
          <Skeleton className="mt-1 h-3 w-1/2" />
        </div>
      ))}
    </div>
  );
}

export default function HomePage() {
  const [buckets, setBuckets] = useState<TeluguBuckets | null>(null);
  const [heroSlides, setHeroSlides] = useState<Movie[]>([]);
  const [heroIndex, setHeroIndex] = useState(0);
  const [heroPaused, setHeroPaused] = useState(false);
  const [heroSource, setHeroSource] = useState<"latest" | "recent" | "showcase">("latest");
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState(false);
  // Persisted watchlist state, not local-only: the bell adds the movie to
  // the signed-in user's watchlist (POST /api/v1/social/movies/{id}/
  // watchlist), which is the closest real persisted reminder the backend
  // has — there is no reminders endpoint. The set is loaded from the
  // server so it survives reloads.
  const [reminded, setReminded] = useState<Set<number>>(new Set());
  const [remindBusy, setRemindBusy] = useState<Set<number>>(new Set());
  const [remindNotice, setRemindNotice] = useState<string | null>(null);
  const { isAuthenticated } = useAuthStore();

  useEffect(() => {
    if (!isAuthenticated) {
      setReminded(new Set());
      return;
    }
    let cancelled = false;
    api
      .get<ApiResponse<Movie[]>>("/api/v1/social/watchlist")
      .then((res) => {
        if (!cancelled && res?.data) {
          setReminded(new Set(res.data.map((m) => m.id)));
        }
      })
      .catch(() => {
        // Watchlist unavailable — the bell falls back to an error note.
      });
    return () => {
      cancelled = true;
    };
  }, [isAuthenticated]);

  // N1: the free backend sleeps when idle and takes 2–4 min to wake, while
  // the Vercel proxy gives up after ~60–120s — so the first load attempt
  // usually fails and the page shows the error + misleading "no releases"
  // rails. The first attempt still wakes the backend, so retrying a few
  // seconds later normally succeeds. Retry up to 3 attempts before
  // showing the error, and keep the skeletons up while retrying (never
  // the empty-rail text — a failed load is not "no releases").
  const loadCatalogue = useCallback(
    async (signal: { cancelled: boolean }): Promise<void> => {
      setLoading(true);
      setLoadError(false);
      for (let attempt = 0; attempt < 3; attempt++) {
        try {
          const [b, h] = await Promise.all([fetchTeluguBuckets(), fetchHeroMovie()]);
          if (signal.cancelled) return;
          // totalTelugu 0 with no hero means the fetch failed, not that
          // the catalogue is empty (it holds ~3,777 Telugu films).
          if (b.totalTelugu === 0 && !h && attempt < 2) {
            await new Promise((r) => setTimeout(r, 5000));
            continue;
          }
          setBuckets(b);
          // Hero carousel: the newest releases first (up to 7, newest first).
          // Fall back to recent releases, then to the single RRR showcase
          // if nothing dated exists.
          if (b.latest.length > 0) {
            setHeroSlides(b.latest);
            setHeroSource("latest");
          } else if (b.recent.length > 0) {
            setHeroSlides(b.recent);
            setHeroSource("recent");
          } else if (h) {
            setHeroSlides([h]);
            setHeroSource("showcase");
          }
          setHeroIndex(0);
          setLoadError(b.totalTelugu === 0 && !h);
          setLoading(false);
          return;
        } catch {
          if (signal.cancelled) return;
          if (attempt < 2) {
            await new Promise((r) => setTimeout(r, 5000));
            continue;
          }
          setLoadError(true);
          setLoading(false);
          return;
        }
      }
    },
    []
  );

  useEffect(() => {
    const signal = { cancelled: false };
    void loadCatalogue(signal);
    return () => {
      signal.cancelled = true;
    };
  }, [loadCatalogue]);

  // Auto-advance the hero carousel every ~5s. Pauses while the visitor
  // hovers over the hero or focuses its controls, and the countdown
  // restarts whenever they pick a slide manually.
  useEffect(() => {
    if (heroSlides.length <= 1 || heroPaused) return;
    const t = setTimeout(() => {
      setHeroIndex((i) => (i + 1) % heroSlides.length);
    }, 5000);
    return () => clearTimeout(t);
  }, [heroSlides.length, heroPaused, heroIndex]);

  const toggleRemind = async (id: number, title: string) => {
    // Public pages never bounce an anonymous visitor to login, so the
    // bell explains instead of redirecting when there is no session.
    if (!isAuthenticated) {
      setRemindNotice(`Sign in to save a reminder for “${title}”.`);
      return;
    }
    if (remindBusy.has(id)) return;
    setRemindBusy((prev) => new Set(prev).add(id));
    try {
      const res = await api.post<ApiResponse<{ inWatchlist: boolean }>>(
        `/api/v1/social/movies/${id}/watchlist`
      );
      const inWatchlist = res?.data?.inWatchlist;
      setReminded((prev) => {
        const next = new Set(prev);
        if (inWatchlist === false) next.delete(id);
        else if (inWatchlist === true) next.add(id);
        return next;
      });
      setRemindNotice(
        inWatchlist === false
          ? `Removed “${title}” from your watchlist.`
          : `“${title}” is in your watchlist — you'll find it under My Movies.`
      );
    } catch (e) {
      setRemindNotice(
        `Couldn't save that reminder: ${(e as Error)?.message ?? "please try again."}`
      );
    } finally {
      setRemindBusy((prev) => {
        const next = new Set(prev);
        next.delete(id);
        return next;
      });
    }
  };

  const hero = heroSlides[heroIndex] ?? null;
  const heroYear = hero?.releaseDate ? hero.releaseDate.slice(0, 4) : "";
  const heroBackdrop = hero?.bannerUrl || hero?.posterUrl;
  const heroLabel =
    heroSource === "latest" ? "Latest release" : heroSource === "recent" ? "Recent release" : "Featured";

  return (
    <div className="min-h-screen bg-[#0A0A0A] text-[#F5F1E8]">
      <SiteNav />

      {/* ============================ HERO ============================ */}
      <section
        className="relative overflow-hidden"
        aria-label="Latest releases"
        aria-roledescription="carousel"
        onMouseEnter={() => setHeroPaused(true)}
        onMouseLeave={() => setHeroPaused(false)}
        onFocus={() => setHeroPaused(true)}
        onBlur={() => setHeroPaused(false)}
      >
        <div className="absolute inset-0 bg-gradient-to-br from-[#E50914]/25 via-[#0A0A0A] to-[#0A0A0A]" />
        <AnimatePresence>
          {heroBackdrop && (
            <motion.img
              key={hero?.id ?? "none"}
              src={heroBackdrop}
              alt=""
              aria-hidden="true"
              initial={{ opacity: 0 }}
              animate={{ opacity: 0.6 }}
              exit={{ opacity: 0 }}
              transition={{ duration: 0.7 }}
              className="absolute inset-0 h-full w-full object-cover object-top"
            />
          )}
        </AnimatePresence>
        <div className="absolute inset-0 bg-gradient-to-t from-[#0A0A0A] via-[#0A0A0A]/55 to-transparent" />
        <div className="absolute inset-0 bg-gradient-to-r from-[#0A0A0A]/85 via-[#0A0A0A]/30 to-transparent" />

        <div className="relative mx-auto flex min-h-[540px] max-w-7xl flex-col justify-end px-4 pb-10 pt-24 md:min-h-[640px] md:pb-16">
          <span className="inline-flex w-fit items-center gap-2 rounded-full border border-[#E8B84B]/60 bg-black/50 px-3 py-1 text-xs font-semibold uppercase tracking-widest text-[#E8B84B]">
            {heroLabel}
          </span>
          <AnimatePresence mode="wait">
            <motion.div
              key={hero?.id ?? "loading"}
              initial={{ opacity: 0, y: 8 }}
              animate={{ opacity: 1, y: 0 }}
              exit={{ opacity: 0 }}
              transition={{ duration: 0.35 }}
            >
              {loading && !hero ? (
                <div className="mt-4 space-y-3">
                  <Skeleton className="h-14 w-64 md:h-24 md:w-96" />
                  <Skeleton className="h-5 w-72 max-w-full" />
                </div>
              ) : (
                <>
                  <h1 className="font-display mt-4 text-6xl font-black leading-none tracking-tight md:text-8xl">
                    {hero?.title ?? "MOPO"}
                  </h1>
                  {hero?.tagline && (
                    <p className="mt-3 text-lg font-medium italic text-[#F5F1E8]/90 md:text-2xl">
                      {hero.tagline}
                    </p>
                  )}
                  {hero && (
                    <p className="mt-3 flex flex-wrap items-center gap-x-3 gap-y-1 text-sm text-[#F5F1E8]/85">
                      {hero.tmdbRating ? (
                        <span className="inline-flex items-center gap-1 font-semibold text-[#E8B84B]">
                          <Star className="h-4 w-4 fill-[#E8B84B]" /> {hero.tmdbRating.toFixed(1)} TMDB
                        </span>
                      ) : null}
                      {heroYear && <span>{heroYear}</span>}
                      <span>Telugu</span>
                      {hero.runtimeMinutes ? <span>{Math.floor(hero.runtimeMinutes / 60)}h {hero.runtimeMinutes % 60}m</span> : null}
                      {hero.genre ? <span>{hero.genre.split(",")[0].trim()}</span> : null}
                    </p>
                  )}
                </>
              )}
              <p className="mt-5 max-w-xl text-base font-medium leading-relaxed text-[#F5F1E8] md:text-lg">
                Track Telugu films. See what&apos;s running. Tell your friends
                what&apos;s good.
              </p>
              <div className="mt-6 flex flex-wrap items-center gap-3">
                {hero?.trailerUrl ? (
                  <a
                    href={hero.trailerUrl}
                    target="_blank"
                    rel="noreferrer"
                    className="inline-flex h-11 items-center gap-2 rounded-full bg-[#E50914] px-5 text-sm font-semibold text-white transition-colors hover:bg-[#B30710]"
                  >
                    <Play className="h-4 w-4 fill-white" /> Watch trailer
                  </a>
                ) : null}
                {hero ? (
                  <Link
                    href={`/b2c/movies/${hero.id}`}
                    className="inline-flex h-11 items-center gap-2 rounded-full border border-white/30 bg-white/10 px-5 text-sm font-semibold text-white backdrop-blur transition-colors hover:bg-white/20"
                  >
                    <Info className="h-4 w-4" /> More info
                  </Link>
                ) : null}
              </div>
            </motion.div>
          </AnimatePresence>
          {heroSlides.length > 1 && (
            <div className="mt-6 flex items-center justify-between gap-2" aria-label="Choose a latest release">
              <div className="flex items-center gap-2">
                {heroSlides.map((m, i) => (
                  <button
                    key={m.id}
                    type="button"
                    onClick={() => setHeroIndex(i)}
                    aria-label={`Show ${m.title}`}
                    aria-current={i === heroIndex}
                    className={`h-2 rounded-full transition-all ${
                      i === heroIndex ? "w-8 bg-[#E50914]" : "w-2 bg-white/40 hover:bg-white/70"
                    }`}
                  />
                ))}
              </div>
              {/* NB-7: the chevrons used to sit vertically centered
                  (absolute left/right-2 top-1/2), which put the prev button
                  right on top of the first letter of the huge hero title
                  ("V" of "Vrushakarma"). They now live in the bottom row
                  with the dots, clear of the title at every width. */}
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={() => setHeroIndex((i) => (i - 1 + heroSlides.length) % heroSlides.length)}
                  aria-label="Previous latest release"
                  className="flex h-9 w-9 items-center justify-center rounded-full bg-black/50 text-white backdrop-blur transition-colors hover:bg-black/80"
                >
                  <ChevronLeft className="h-5 w-5" />
                </button>
                <button
                  type="button"
                  onClick={() => setHeroIndex((i) => (i + 1) % heroSlides.length)}
                  aria-label="Next latest release"
                  className="flex h-9 w-9 items-center justify-center rounded-full bg-black/50 text-white backdrop-blur transition-colors hover:bg-black/80"
                >
                  <ChevronRight className="h-5 w-5" />
                </button>
              </div>
            </div>
          )}
        </div>
      </section>

      <main className="mx-auto max-w-7xl px-4">
        {/* ====================== PROMOTIONS ====================== */}
        {/* Step 5 + P4: real promotions, giveaways and live events from
            the backend, with filter tabs (All / Giveaways / Trailers /
            Interviews / Events). The old "Sample promotion" cards and the
            "Promote your movie" producer card are gone — the producer
            entry is "For Studios" in the top nav and in the footer. */}
        <section id="promotions" aria-label="Promotions running" className="scroll-mt-20 py-10 md:py-14">
          <SectionLabel>Promotions running</SectionLabel>
          <SectionRule />
          <p className="mt-3 max-w-2xl text-sm leading-relaxed text-[#A8A29A] md:text-base">
            What studios are promoting right now — the trailers, teasers and
            drops Movie Lovers are actually watching and sharing.
          </p>

          <PromotionsFeed />
        </section>

        {/* ==================== THIS WEEK ON OTT ==================== */}
        {/* Renders nothing until the backend returns this week's titles. */}
        <OttReleasesTeaser />

        {/* ====================== LIVE EVENTS ====================== */}
        {/* Renders nothing until a studio schedules one. */}
        <LiveEventsSection />

        {/* ========================= MOVIES ========================= */}
        <section id="movies" aria-label="Telugu movies" className="scroll-mt-20 py-10 md:py-14">
          <SectionLabel>Telugu movies</SectionLabel>
          <SectionRule />
          <p className="mt-3 text-sm leading-relaxed text-[#A8A29A] md:text-base">
            {buckets?.totalTelugu
              ? `${buckets.totalTelugu.toLocaleString("en-IN")} Telugu films — what just released, what came recently, and what's coming next.`
              : "What just released, what came recently, and what's coming next."}
          </p>

          {loadError && (
            <div className="mt-6 flex flex-wrap items-center gap-3 rounded-xl border border-[#2A2A2A] bg-[#141414] p-4">
              <p className="flex-1 text-sm text-[#A8A29A]">
                The movie catalogue couldn&apos;t be reached just now — the
                server was probably waking up. Please try again; the rest of
                the site is unaffected.
              </p>
              <button
                type="button"
                onClick={() => void loadCatalogue({ cancelled: false })}
                className="rounded-full bg-[#E50914] px-4 py-2 text-sm font-semibold text-white transition-colors hover:bg-[#B30710]"
              >
                Try again
              </button>
            </div>
          )}

          <div className="mt-8 space-y-10">
            <div>
              <div className="flex items-baseline justify-between gap-4">
                <h3 className="font-display text-xl font-extrabold md:text-2xl">Latest</h3>
                <span className="text-xs font-medium uppercase tracking-wide text-[#A8A29A]">In theaters now · last 30 days</span>
              </div>
              <div className="mt-4">
                {loading ? (
                  <MovieRowSkeleton count={6} />
                ) : (buckets?.latest.length ?? 0) > 0 ? (
                  <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6">
                    {buckets!.latest.map((m) => (
                      <MoviePosterCard key={m.id} movie={m} status="In theaters now" />
                    ))}
                  </div>
                ) : !loadError ? (
                  <p className="text-sm text-[#A8A29A]">No Telugu releases in the last 30 days.</p>
                ) : null}
              </div>
            </div>

            <div>
              <div className="flex items-baseline justify-between gap-4">
                <h3 className="font-display text-xl font-extrabold md:text-2xl">Recent</h3>
                <span className="text-xs font-medium uppercase tracking-wide text-[#A8A29A]">Last 90 days</span>
              </div>
              <div className="mt-4">
                {loading ? (
                  <MovieRowSkeleton count={6} />
                ) : (buckets?.recent.length ?? 0) > 0 ? (
                  <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6">
                    {buckets!.recent.map((m) => (
                      <MoviePosterCard key={m.id} movie={m} />
                    ))}
                  </div>
                ) : !loadError ? (
                  <p className="text-sm text-[#A8A29A]">No other recent Telugu releases.</p>
                ) : null}
              </div>
            </div>

            <div className="grid gap-10 lg:grid-cols-2">
              <div>
                <div className="flex items-baseline justify-between gap-4">
                  <h3 className="font-display text-xl font-extrabold md:text-2xl">Upcoming</h3>
                  <span className="text-xs font-medium uppercase tracking-wide text-[#A8A29A]">Releasing soon</span>
                </div>
                {remindNotice && (
                  <p role="status" className="mt-3 rounded-lg border border-[#E8B84B]/40 bg-[#E8B84B]/10 px-3 py-2 text-xs text-[#F5F1E8]">
                    {remindNotice}
                  </p>
                )}
                <div className="mt-4">
                  {loading ? (
                    <MovieRowSkeleton count={4} />
                  ) : (buckets?.upcoming.length ?? 0) > 0 ? (
                    <div className="grid grid-cols-2 gap-4 sm:grid-cols-3">
                      {buckets!.upcoming.map((m) => (
                        <div key={m.id} className="relative">
                          <MoviePosterCard
                            movie={m}
                            status={`Releasing ${formatReleaseDate(m.releaseDate)}`}
                          />
                          <button
                            type="button"
                            onClick={() => void toggleRemind(m.id, m.title)}
                            disabled={remindBusy.has(m.id)}
                            aria-label={reminded.has(m.id) ? `Remove ${m.title} from your watchlist` : `Save ${m.title} to your watchlist as a reminder`}
                            aria-pressed={reminded.has(m.id)}
                            title={reminded.has(m.id) ? "In your watchlist" : "Save to watchlist"}
                            className={`absolute right-2 top-2 flex h-8 w-8 items-center justify-center rounded-full backdrop-blur transition-colors ${
                              reminded.has(m.id)
                                ? "bg-[#E8B84B] text-black"
                                : "bg-black/70 text-white hover:bg-black/90"
                            }`}
                          >
                            {reminded.has(m.id) ? (
                              <BellRing className="h-4 w-4" />
                            ) : (
                              <Bell className="h-4 w-4" />
                            )}
                          </button>
                          {reminded.has(m.id) && (
                            <span className="absolute left-2 top-2 rounded-full bg-[#E8B84B] px-2 py-0.5 text-[11px] font-semibold text-black">
                              In watchlist ✓
                            </span>
                          )}
                        </div>
                      ))}
                    </div>
                  ) : !loadError ? (
                    <p className="text-sm text-[#A8A29A]">No upcoming Telugu releases listed yet.</p>
                  ) : null}
                </div>
              </div>

              <div>
                <h3 className="font-display text-xl font-extrabold md:text-2xl">Most anticipated</h3>
                <p className="mt-1 text-xs font-medium uppercase tracking-wide text-[#A8A29A]">
                  What Movie Lovers are waiting for
                </p>
                <ol className="mt-4 divide-y divide-[#2A2A2A] rounded-2xl border border-[#2A2A2A] bg-[#141414]">
                  {loading ? (
                    Array.from({ length: 5 }).map((_, i) => (
                      <li key={i} className="flex items-center gap-4 px-4 py-3">
                        <Skeleton className="h-8 w-8" />
                        <div className="flex-1">
                          <Skeleton className="h-4 w-2/3" />
                          <Skeleton className="mt-1 h-3 w-1/3" />
                        </div>
                      </li>
                    ))
                  ) : (buckets?.anticipated.length ?? 0) > 0 ? (
                    buckets!.anticipated.map((m, i) => (
                      <li key={m.id}>
                        <Link href={`/b2c/movies/${m.id}`} className="group flex items-center gap-4 px-4 py-3">
                          <span className="font-bebas w-8 shrink-0 text-center text-4xl leading-none text-[#E8B84B]">
                            {i + 1}
                          </span>
                          <span className="min-w-0 flex-1">
                            <span className="block truncate font-semibold text-[#F5F1E8] group-hover:text-[#E50914]">
                              {m.title}
                            </span>
                            <span className="block text-xs text-[#A8A29A]">
                              Releasing {formatReleaseDate(m.releaseDate)}
                            </span>
                          </span>
                          {m.tmdbRating ? (
                            <span className="inline-flex shrink-0 items-center gap-1 text-sm font-semibold text-[#E8B84B]">
                              <Star className="h-3.5 w-3.5 fill-[#E8B84B]" /> {m.tmdbRating.toFixed(1)}
                            </span>
                          ) : null}
                        </Link>
                      </li>
                    ))
                  ) : !loadError ? (
                    <li className="px-4 py-6 text-sm text-[#A8A29A]">
                      No anticipated releases listed yet.
                    </li>
                  ) : null}
                  {!loading && (buckets?.dateTba.length ?? 0) > 0 && (
                    <li className="px-4 py-3">
                      <p className="text-xs font-semibold uppercase tracking-wide text-[#A8A29A]">
                        Date TBA
                      </p>
                      <div className="mt-2 flex flex-wrap gap-2">
                        {buckets!.dateTba.map((m) => (
                          <Link
                            key={m.id}
                            href={`/b2c/movies/${m.id}`}
                            className="rounded-full border border-[#2A2A2A] bg-[#1A1A1A] px-3 py-1 text-xs font-medium text-[#F5F1E8] transition-colors hover:border-[#E50914]"
                          >
                            {m.title}
                          </Link>
                        ))}
                      </div>
                    </li>
                  )}
                </ol>
              </div>
            </div>
          </div>

          <div className="mt-8">
            <Link
              href="/b2c/discover"
              className="inline-flex h-11 items-center gap-2 rounded-full border border-[#2A2A2A] bg-[#141414] px-5 text-sm font-semibold text-[#F5F1E8] transition-colors hover:border-[#E50914]"
            >
              Browse all movies <ArrowRight className="h-4 w-4" />
            </Link>
          </div>
        </section>

        {/* ========================= TRENDING ========================= */}
        <MostPopularRail />

        {/* ========================= REVIEWS ========================= */}
        <section id="reviews" aria-label="Reviews from Movie Lovers" className="scroll-mt-20 py-10 md:py-14">
          <SectionLabel>What Movie Lovers are saying</SectionLabel>
          <SectionRule />
          <p className="mt-3 text-sm leading-relaxed text-[#A8A29A] md:text-base">
            Reviews from Movie Lovers — what they actually think, not what the
            trailers promise. <span className="text-[#E8B84B]">Sample reviews below.</span>
          </p>
          <div className="mt-6 grid gap-4 md:grid-cols-3">
            {SAMPLE_REVIEWS.map((r) => (
              <article
                key={r.movie}
                className="rounded-2xl border border-[#2A2A2A] bg-[#141414] p-5"
              >
                <div className="flex items-center justify-between gap-2">
                  <span className="inline-flex items-center gap-1 text-sm font-semibold text-[#E8B84B]" aria-label={`${r.stars} out of 10 stars from Movie Lovers`}>
                    {Array.from({ length: 10 }).map((_, i) => (
                      <Star
                        key={i}
                        className={`h-4 w-4 ${i < r.stars ? "fill-[#E8B84B]" : "text-[#2A2A2A]"}`}
                      />
                    ))}
                    <span className="ml-1 text-xs font-medium text-[#A8A29A]">Movie Lovers</span>
                  </span>
                  <span className="rounded-full bg-black/60 px-2 py-0.5 text-[11px] font-semibold uppercase tracking-wide text-[#E8B84B]">
                    Sample
                  </span>
                </div>
                <h3 className="mt-3 font-semibold text-[#F5F1E8]">{r.movie}</h3>
                <p className="mt-2 text-sm leading-relaxed text-[#A8A29A]">{r.text}</p>
                <p className="mt-3 text-xs text-[#A8A29A]">— Sample Movie Lover</p>
              </article>
            ))}
          </div>
        </section>
      </main>

      <SiteFooter />
    </div>
  );
}
