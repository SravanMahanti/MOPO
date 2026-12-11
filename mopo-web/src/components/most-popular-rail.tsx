"use client";

import { useQuery } from "@tanstack/react-query";
import Link from "next/link";
import { Clapperboard, Star, TrendingUp } from "lucide-react";
import { publicGet } from "@/lib/api";
import type { ApiResponse, Movie, PagedResponse } from "@/lib/types";

/**
 * IMDb most-popular rail — homepage "Trending / Most popular".
 * No new endpoint: GET /api/v1/movies?sort=popular (the list default).
 * Public read via publicGet — anonymous visitors never bounce to login.
 * Renders nothing when the list is unavailable.
 */
export function MostPopularRail() {
  const { data, isLoading } = useQuery({
    queryKey: ["movies-popular"],
    queryFn: () =>
      publicGet<ApiResponse<PagedResponse<Movie>>>("/api/v1/movies", {
        sort: "popular",
        size: 12,
        // NB-2: the rail used to query the whole catalogue, so "Trending"
        // was Hollywood blockbusters only. MOPO is Telugu-first — the
        // rail shows Telugu films, like the homepage rails.
        // originalLanguage=te = Telugu-ORIGINAL films. The old
        // language=Telugu matched the spoken-languages field (dubbed-in
        // films in, some Telugu originals out); `language` is only for
        // spoken-availability semantics, which a rail does not want.
        // No q => display tier only, no context_only historical records.
        originalLanguage: "te",
      }),
  });

  const movies = data?.data?.items ?? [];
  if (!isLoading && movies.length === 0) return null;

  return (
    <section aria-label="Trending most popular" className="scroll-mt-20 py-10 md:py-14">
      <div className="flex items-baseline justify-between gap-4">
        <h2 className="font-bebas text-4xl tracking-wide text-[#F5F1E8] md:text-5xl">
          Trending · Most popular
        </h2>
        <Link
          href="/b2c/discover"
          className="shrink-0 text-sm font-semibold text-[#E50914] hover:underline"
        >
          Browse all →
        </Link>
      </div>
      <div className="mt-2 h-1 w-16 rounded-full bg-[#E50914]" />
      <p className="mt-3 text-sm leading-relaxed text-[#A8A29A] md:text-base">
        What Movie Lovers are watching most right now.
      </p>

      {isLoading ? (
        <div className="mt-6 flex gap-4 overflow-hidden">
          {Array.from({ length: 6 }).map((_, i) => (
            <div key={i} className="w-[140px] shrink-0 md:w-[160px]">
              <div className="aspect-[2/3] w-full animate-pulse rounded-xl bg-[#1A1A1A]" />
              <div className="mt-2 h-4 w-3/4 animate-pulse rounded bg-[#1A1A1A]" />
            </div>
          ))}
        </div>
      ) : (
        <div className="mt-6 flex gap-4 overflow-x-auto pb-2">
          {movies.map((m, i) => (
            <Link
              key={m.id}
              href={`/b2c/movies/${m.id}`}
              className="group w-[140px] shrink-0 md:w-[160px]"
            >
              <div className="relative aspect-[2/3] w-full overflow-hidden rounded-xl bg-[#1A1A1A]">
                {m.posterUrl ? (
                  <img
                    src={m.posterUrl}
                    alt={m.title}
                    loading="lazy"
                    className="h-full w-full object-cover transition-transform duration-300 group-hover:scale-105"
                  />
                ) : (
                  <div className="flex h-full w-full items-center justify-center">
                    <Clapperboard className="h-8 w-8 text-[#A8A29A]" />
                  </div>
                )}
                <span className="font-bebas absolute left-2 top-1 text-4xl leading-none text-[#E8B84B] drop-shadow-[0_1px_2px_rgba(0,0,0,0.9)]">
                  {i + 1}
                </span>
                {m.tmdbRating ? (
                  <div className="absolute right-2 top-2 flex items-center gap-1 rounded-full bg-black/70 px-2 py-0.5 text-xs font-semibold text-[#E8B84B]">
                    <Star className="h-3 w-3 fill-[#E8B84B]" /> {m.tmdbRating.toFixed(1)}
                  </div>
                ) : null}
              </div>
              <p className="mt-2 truncate text-sm font-semibold text-[#F5F1E8] group-hover:text-[#E50914]">
                {m.title}
              </p>
              <p className="mt-0.5 truncate text-xs text-[#A8A29A]">
                {m.releaseDate ? m.releaseDate.slice(0, 4) : "Date TBA"}
              </p>
            </Link>
          ))}
        </div>
      )}
      <p className="mt-2 inline-flex items-center gap-1.5 text-xs text-[#A8A29A]">
        <TrendingUp className="h-3.5 w-3.5" /> Ranked by what Movie Lovers are watching
      </p>
    </section>
  );
}
