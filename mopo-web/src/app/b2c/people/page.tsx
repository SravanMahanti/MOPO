"use client";

import { Suspense } from "react";
import { useSearchParams } from "next/navigation";
import Link from "next/link";
import { useQuery } from "@tanstack/react-query";
import { motion } from "framer-motion";
import { Clapperboard, Star, User } from "lucide-react";
import { publicGet } from "@/lib/api";
import type { ApiResponse, Movie } from "@/lib/types";
import { Skeleton } from "@/components/ui/skeleton";

/**
 * IMDb person page — /b2c/people?name=…
 * GET /api/v1/people?name=… returns the movies whose cast contains the
 * name (case-insensitive), newest first. Public read via publicGet, so an
 * anonymous visitor is never bounced to login. Cast names on the movie
 * detail page link here.
 */

function PersonPageInner() {
  const searchParams = useSearchParams();
  const name = (searchParams.get("name") ?? "").trim();

  const { data, isLoading } = useQuery({
    queryKey: ["person", name],
    queryFn: () =>
      name
        ? publicGet<ApiResponse<Movie[]>>("/api/v1/people", { name })
        : Promise.resolve(null),
    enabled: name.length > 0,
  });

  const movies = data?.data ?? [];

  if (!name) {
    return (
      <div className="flex flex-col items-center justify-center py-24">
        <User className="mb-4 h-16 w-16 text-[var(--mopo-muted)]" />
        <h2 className="text-xl font-bold">No person selected</h2>
        <p className="mt-2 text-sm text-[var(--mopo-muted)]">
          Open a cast member from a movie page to see their filmography.
        </p>
        <Link
          href="/b2c/discover"
          className="mt-4 text-sm font-semibold text-[var(--mopo-primary)] hover:underline"
        >
          Browse movies →
        </Link>
      </div>
    );
  }

  return (
    <motion.div initial={{ opacity: 0 }} animate={{ opacity: 1 }} className="space-y-6">
      <div>
        <p className="text-xs font-semibold uppercase tracking-widest text-[var(--mopo-muted)]">
          Filmography
        </p>
        <h1 className="mt-1 text-3xl font-extrabold tracking-tight md:text-4xl">{name}</h1>
        {!isLoading && (
          <p className="mt-2 text-sm text-[var(--mopo-muted)]">
            {movies.length === 0
              ? `No movies found with ${name} in the cast.`
              : `${movies.length} ${movies.length === 1 ? "movie" : "movies"} — newest first.`}
          </p>
        )}
      </div>

      {isLoading ? (
        <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5">
          {Array.from({ length: 5 }).map((_, i) => (
            <div key={i}>
              <Skeleton className="aspect-[2/3] w-full rounded-xl" />
              <Skeleton className="mt-2 h-4 w-3/4" />
            </div>
          ))}
        </div>
      ) : movies.length === 0 ? (
        <div className="rounded-[var(--radius-lg)] border border-[var(--mopo-border)] p-6 text-sm text-[var(--mopo-muted)]">
          No movies found with &ldquo;{name}&rdquo; in the cast. The name may be
          spelled differently in the credits — try it from a cast list on a
          movie page.
        </div>
      ) : (
        <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5">
          {movies.map((m) => (
            <Link key={m.id} href={`/b2c/movies/${m.id}`} className="group min-w-0">
              <div className="relative aspect-[2/3] w-full overflow-hidden rounded-xl bg-[var(--mopo-input-bg)]">
                {m.posterUrl ? (
                  <img
                    src={m.posterUrl}
                    alt={m.title}
                    loading="lazy"
                    className="h-full w-full object-cover transition-transform duration-300 group-hover:scale-105"
                  />
                ) : (
                  <div className="flex h-full w-full flex-col items-center justify-center gap-2 p-3 text-center">
                    <Clapperboard className="h-8 w-8 text-[var(--mopo-muted)]" />
                    <span className="text-xs text-[var(--mopo-muted)]">Poster coming soon</span>
                  </div>
                )}
                {m.tmdbRating ? (
                  <div className="absolute right-2 top-2 flex items-center gap-1 rounded-full bg-black/70 px-2 py-0.5 text-xs font-semibold text-[#E8B84B]">
                    <Star className="h-3 w-3 fill-[#E8B84B]" /> {m.tmdbRating.toFixed(1)}
                  </div>
                ) : null}
              </div>
              <p className="mt-2 truncate text-sm font-semibold group-hover:text-[var(--mopo-primary)]">
                {m.title}
              </p>
              <p className="mt-0.5 truncate text-xs text-[var(--mopo-muted)]">
                {m.releaseDate ? m.releaseDate.slice(0, 4) : "Date TBA"}
                {m.genre ? ` · ${m.genre.split(",")[0].trim()}` : ""}
              </p>
            </Link>
          ))}
        </div>
      )}
    </motion.div>
  );
}

export default function PersonPage() {
  return (
    <Suspense>
      <PersonPageInner />
    </Suspense>
  );
}
