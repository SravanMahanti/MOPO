"use client";

import { useState, useCallback, useEffect, Suspense } from "react";
import { useQuery, useInfiniteQuery } from "@tanstack/react-query";
import { useSearchParams } from "next/navigation";
import { motion, AnimatePresence } from "framer-motion";
import {
  Search, Film, Star, Play, ChevronRight, SlidersHorizontal, X, Loader2,
} from "lucide-react";
import Link from "next/link";
import { publicGet } from "@/lib/api";
import { isHistoricalRecord, type ApiResponse, type PagedResponse, type Movie } from "@/lib/types";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Badge } from "@/components/ui/badge";
import { Skeleton } from "@/components/ui/skeleton";
import { EmptyState } from "@/components/ui/empty-state";

const GENRES = [
  "All", "Action", "Drama", "Comedy", "Horror", "Sci-Fi",
  "Romance", "Thriller", "Animation", "Documentary", "Adventure",
];

const SORT_OPTIONS = [
  { value: "popularity", label: "Popular" },
  { value: "releaseDate", label: "Latest" },
  { value: "tmdbRating", label: "Top Rated" },
];

/** Turn a YouTube watch / youtu.be / shorts link into an embed URL.
    The movie page only handles youtube.com/watch — youtu.be links (the
    common share form) need handling too, or the trailer never plays. */
function toYouTubeEmbedUrl(url: string): string | null {
  try {
    const u = new URL(url);
    let id: string | null = null;
    if (u.hostname === "youtu.be") {
      id = u.pathname.slice(1).split("/")[0] || null;
    } else if (u.hostname.endsWith("youtube.com")) {
      if (u.pathname === "/watch") id = u.searchParams.get("v");
      else if (u.pathname.startsWith("/embed/")) id = u.pathname.split("/")[2] ?? null;
      else if (u.pathname.startsWith("/shorts/")) id = u.pathname.split("/")[2] ?? null;
    }
    if (!id) return null;
    return `https://www.youtube.com/embed/${id}?autoplay=1&rel=0`;
  } catch {
    return null;
  }
}

const container = {
  hidden: { opacity: 0 },
  show: { opacity: 1, transition: { staggerChildren: 0.05 } },
};
const fadeUp = {
  hidden: { opacity: 0, y: 20 },
  show: { opacity: 1, y: 0, transition: { duration: 0.4 } },
};

function MovieCard({ movie }: { movie: Movie }) {
  // context_only = old / poster-less historical record. Search returns
  // these alongside display films (ranked by the API — order is kept
  // as returned); they get a styled placeholder instead of a poster
  // image (never a broken <img>) plus a "Historical record" badge.
  // Display-tier cards are unchanged.
  const historical = isHistoricalRecord(movie);
  const year = movie.releaseDate?.slice(0, 4);
  return (
    <Link href={`/b2c/movies/${movie.id}`} className="group block min-w-0">
      <motion.div
        variants={fadeUp}
        whileHover={{ scale: 1.03 }}
        transition={{ duration: 0.2 }}
        className="relative min-w-0"
      >
        <div className="relative aspect-[2/3] rounded-[var(--radius-lg)] overflow-hidden bg-[var(--mopo-input-bg)]">
          {movie.posterUrl && !historical ? (
            <img
              src={movie.posterUrl}
              alt={movie.title}
              className="h-full w-full object-cover transition-transform duration-500 group-hover:scale-110"
            />
          ) : historical ? (
            <div
              data-testid="movie-poster-placeholder"
              className="flex h-full w-full min-w-0 flex-col items-center justify-center gap-2 bg-gradient-to-b from-[var(--mopo-input-bg)] to-black/40 p-3 text-center"
            >
              <Film className="h-8 w-8 shrink-0 text-[var(--mopo-muted)]" />
              <p className="line-clamp-3 max-w-full break-words text-sm font-semibold leading-snug text-[var(--mopo-text-primary)]">
                {movie.title}
              </p>
              {year && <p className="text-xs text-[var(--mopo-muted)]">{year}</p>}
            </div>
          ) : (
            <div className="flex h-full items-center justify-center">
              <Film className="h-12 w-12 text-[var(--mopo-muted)]" />
            </div>
          )}
          {historical && (
            <div className="absolute left-2 top-2 max-w-[calc(100%-1rem)]">
              <Badge
                variant="secondary"
                data-testid="historical-record-badge"
                className="max-w-full truncate px-2 py-0.5 text-[9px] normal-case tracking-normal backdrop-blur-sm sm:text-[10px]"
              >
                Historical record
              </Badge>
            </div>
          )}
          <div className="absolute inset-0 bg-gradient-to-t from-black/80 via-transparent to-transparent opacity-0 group-hover:opacity-100 transition-opacity duration-300" />
          <div className="absolute bottom-0 left-0 right-0 p-3 translate-y-full group-hover:translate-y-0 transition-transform duration-300">
            <p className="text-xs text-white/80 line-clamp-2">{movie.description}</p>
          </div>
          {movie.tmdbRating && !historical ? (
            <div className="absolute top-2 right-2">
              <Badge variant="accent" className="text-[10px] backdrop-blur-sm">
                <Star className="mr-0.5 h-3 w-3" /> {movie.tmdbRating.toFixed(1)}
              </Badge>
            </div>
          ) : null}
          {movie.trailerUrl && (
            <div className="absolute inset-0 flex items-center justify-center opacity-0 group-hover:opacity-100 transition-opacity">
              <div className="rounded-full bg-[var(--mopo-primary)] p-3 shadow-xl">
                <Play className="h-5 w-5 text-white" fill="white" />
              </div>
            </div>
          )}
        </div>
        <p className="mt-2 text-sm font-semibold truncate group-hover:text-[var(--mopo-primary)] transition-colors">
          {movie.title}
        </p>
        <div className="flex min-w-0 items-center gap-2 text-xs text-[var(--mopo-muted)]">
          {movie.releaseDate && <span className="shrink-0">{movie.releaseDate.slice(0, 4)}</span>}
          {movie.genre && (
            <span className="min-w-0 truncate">· {movie.genre.split(",")[0].trim()}</span>
          )}
        </div>
      </motion.div>
    </Link>
  );
}

function HeroSkeleton() {
  return <Skeleton className="h-[400px] w-full rounded-[var(--radius-xl)]" />;
}

function GridSkeleton() {
  return (
    <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6 gap-4">
      {Array.from({ length: 12 }).map((_, i) => (
        <div key={i}>
          <Skeleton className="aspect-[2/3] w-full rounded-[var(--radius-lg)]" />
          <Skeleton className="mt-2 h-4 w-3/4" />
          <Skeleton className="mt-1 h-3 w-1/2" />
        </div>
      ))}
    </div>
  );
}

function DiscoverPageContent() {
  const searchParams = useSearchParams();
  const [search, setSearch] = useState("");
  const [selectedGenre, setSelectedGenre] = useState("All");
  const [sortBy, setSortBy] = useState("popularity");
  const [showTrailer, setShowTrailer] = useState(false);

  // The site nav searches here: /b2c/discover?q=... — the query must be
  // applied as the search filter and shown in the in-page search box.
  // useSearchParams is reactive: it re-reads ?q= on every client-side
  // navigation (router.push), not just on first mount. The old
  // window.location.search + mount-only useEffect read the param once and
  // never re-ran when the user searched again from an already-mounted
  // Discover page, so the grid stayed on the default Popular list and the
  // box stayed empty.
  const urlQuery = searchParams.get("q") ?? "";
  useEffect(() => {
    setSearch(urlQuery);
  }, [urlQuery]);

  // The movies list redirects here (/b2c/movies?sort=newest -> ?sort=latest),
  // so the sort can arrive in the URL too — honour it the same way as ?q=.
  const urlSort = searchParams.get("sort") ?? "";
  useEffect(() => {
    if (urlSort === "latest") setSortBy("releaseDate");
    else if (urlSort === "rating") setSortBy("tmdbRating");
    else if (urlSort === "popular") setSortBy("popularity");
  }, [urlSort]);

  const genreParam = selectedGenre === "All" ? undefined : selectedGenre;

  /** Backend MovieApiController: sort = popular | newest | rating | title */
  const sortApi =
    sortBy === "releaseDate" ? "newest" : sortBy === "tmdbRating" ? "rating" : "popular";

  // Public reads use plain fetch (publicGet), never the api client: the api
  // client turns ANY 401/403 into a hard redirect to /auth/login, and an
  // anonymous visitor opening Discover must never be bounced to login.
  // A failed fetch resolves to null and the page shows its empty state.
  const { data: featured, isLoading: featuredLoading } = useQuery({
    queryKey: ["featured-movie"],
    queryFn: () =>
      publicGet<ApiResponse<PagedResponse<Movie>>>("/api/v1/movies", {
        page: 0,
        size: 1,
        sort: "popular",
        // NB-2: Telugu-first, like the grid below — otherwise the hero
        // features a Hollywood blockbuster on a Telugu movie page.
        // originalLanguage=te = Telugu-ORIGINAL (language=Telugu matched
        // spoken languages: dubbed-in in, some originals out). No q, so
        // display tier only — never a context_only historical record.
        originalLanguage: "te",
      }),
  });

  const {
    data: moviesData,
    isLoading,
    isError,
    refetch,
    fetchNextPage,
    hasNextPage,
    isFetchingNextPage,
  } = useInfiniteQuery({
    queryKey: ["discover-movies", search, selectedGenre, sortBy],
    queryFn: async ({ pageParam = 0 }) => {
      const data = await publicGet<ApiResponse<PagedResponse<Movie>>>("/api/v1/movies", {
        page: pageParam,
        size: 18,
        sort: sortApi,
        genre: genreParam,
        q: search.trim() || undefined,
        // NB-2: Discover used to query the whole catalogue, so the
        // "Popular" grid was Hollywood blockbusters (highest TMDB
        // popularity) and no Telugu titles. MOPO is Telugu-first — the
        // browser defaults to Telugu, like the homepage rails.
        // originalLanguage=te = Telugu-ORIGINAL films; the old
        // language=Telugu matched the spoken-languages display field,
        // missing Telugu originals and including dubbed-in films.
        // `language` stays only for spoken-availability semantics.
        // Two-tier catalogue: browsing (no q) is display-tier only;
        // searching (q set) includes context_only historical records
        // automatically on the backend — no includeContext param is
        // sent, and results render in API order with a placeholder
        // poster + "Historical record" badge (see MovieCard).
        originalLanguage: "te",
      });
      // BR-17: publicGet returns null on ANY failure (cold-start timeout,
      // proxy abort, network error). The old code turned that null into an
      // empty page, so a failed first load settled on "No movies found"
      // with no filters — and "Clear Filters" could not fix it, because
      // the filters were already the defaults (no query-key change, no
      // refetch); only a full reload repopulated the grid. A failed fetch
      // is an error, not an empty result: throw so React Query reports
      // isError and the page shows a retry state instead of lying.
      if (!data) throw new Error("Could not load movies. Please try again.");
      return data;
    },
    getNextPageParam: (lastPage) =>
      lastPage.data.hasNext ? lastPage.data.page + 1 : undefined,
    initialPageParam: 0,
    // One automatic retry: a transient cold-start blip usually succeeds
    // on the second attempt (the backend is awake by then). After that,
    // show the error state with a manual retry instead of spinning.
    retry: 1,
  });

  const allMovies = moviesData?.pages.flatMap((p) => p.data.items) ?? [];
  const hero = featured?.data?.items?.[0];
  const heroTrailerEmbed = hero?.trailerUrl ? toYouTubeEmbedUrl(hero.trailerUrl) : null;

  const handleSearch = useCallback(
    (e: React.ChangeEvent<HTMLInputElement>) => setSearch(e.target.value),
    []
  );

  return (
    <div className="space-y-8">
      {/* Hero Section */}
      {featuredLoading ? (
        <HeroSkeleton />
      ) : hero ? (
        <motion.div initial={{ opacity: 0 }} animate={{ opacity: 1 }} className="relative">
          <div className="relative h-[400px] md:h-[480px] rounded-[var(--radius-2xl)] overflow-hidden group">
            {showTrailer && heroTrailerEmbed ? (
              <div className="absolute inset-0 bg-black">
                <iframe
                  key={hero.id}
                  src={heroTrailerEmbed}
                  title={`${hero.title} trailer`}
                  allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture"
                  allowFullScreen
                  className="h-full w-full"
                />
                <button
                  onClick={() => setShowTrailer(false)}
                  aria-label="Close trailer"
                  className="absolute right-3 top-3 z-10 flex h-9 w-9 items-center justify-center rounded-full bg-black/70 text-white backdrop-blur transition-colors hover:bg-black/90"
                >
                  <X className="h-5 w-5" />
                </button>
              </div>
            ) : (
              <>
            {hero.bannerUrl || hero.posterUrl ? (
              <>
                <img
                  src={hero.bannerUrl || hero.posterUrl}
                  alt={hero.title}
                  className="h-full w-full object-cover transition-transform duration-300 group-hover:scale-105"
                />
                <div className="absolute inset-0 bg-gradient-to-t from-black/95 via-black/40 to-black/20" />
              </>
            ) : (
              <div className="h-full w-full bg-gradient-to-r from-[var(--mopo-primary)]/30 via-[var(--mopo-accent)]/10 to-transparent" />
            )}
            <div className="absolute inset-0 flex flex-col justify-end p-8 md:p-10">
              <div className="max-w-2xl">
                <motion.div initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: 0.2 }}>
                  <Badge variant="accent" className="mb-4">Featured Now</Badge>
                </motion.div>
                <motion.h1 initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: 0.3 }} className="text-4xl md:text-5xl font-extrabold text-white mb-3">
                  {hero.title}
                </motion.h1>
                {hero.tagline && (
                  <motion.p initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: 0.4 }} className="text-white/80 mb-5 line-clamp-2 text-lg">
                    {hero.tagline}
                  </motion.p>
                )}
                <motion.div initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: 0.5 }} className="flex gap-3 flex-wrap">
                  <Link href={`/b2c/movies/${hero.id}`}>
                    <Button size="lg" className="gap-2">
                      <Film className="h-4 w-4" /> Explore
                    </Button>
                  </Link>
                  {hero.trailerUrl && (
                    heroTrailerEmbed ? (
                      <Button
                        variant="secondary"
                        size="lg"
                        className="gap-2"
                        onClick={() => setShowTrailer(true)}
                      >
                        <Play className="h-4 w-4 fill-current" /> Trailer
                      </Button>
                    ) : (
                      <a href={hero.trailerUrl} target="_blank" rel="noreferrer">
                        <Button variant="secondary" size="lg" className="gap-2">
                          <Play className="h-4 w-4 fill-current" /> Trailer
                        </Button>
                      </a>
                    )
                  )}
                </motion.div>
              </div>
            </div>
              </>
            )}
          </div>
        </motion.div>
      ) : null}

      {/* Search & Filters */}
      <motion.div
        initial={{ opacity: 0, y: 10 }}
        animate={{ opacity: 1, y: 0 }}
        className="space-y-4"
      >
        <div className="flex flex-col sm:flex-row gap-3">
          <div className="relative flex-1">
            <Search className="absolute left-3 top-1/2 -translate-y-1/2 h-4 w-4 text-[var(--mopo-muted)]" />
            <Input
              placeholder="Search movies, genres, actors..."
              value={search}
              onChange={handleSearch}
              className="pl-10 pr-10 bg-[var(--mopo-input-bg)]/60 border-[var(--mopo-border)] focus:bg-[var(--mopo-input-bg)]"
            />
            {search && (
              <button
                onClick={() => setSearch("")}
                className="absolute right-3 top-1/2 -translate-y-1/2 text-[var(--mopo-muted)] hover:text-[var(--mopo-text-primary)] transition-colors"
              >
                <X className="h-4 w-4" />
              </button>
            )}
          </div>
          <div className="flex items-center gap-2">
            <SlidersHorizontal className="h-4 w-4 text-[var(--mopo-primary)]" />
            <select
              value={sortBy}
              onChange={(e) => setSortBy(e.target.value)}
              className="h-10 rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] px-3 text-sm text-[var(--mopo-text-primary)] focus:outline-none focus:ring-2 focus:ring-[var(--mopo-primary)]/20 font-medium"
            >
              {SORT_OPTIONS.map((opt) => (
                <option key={opt.value} value={opt.value}>{opt.label}</option>
              ))}
            </select>
          </div>
        </div>

        {/* Genre Chips */}
        <div className="space-y-2">
          <p className="text-xs font-semibold text-[var(--mopo-muted)] uppercase tracking-wide">Genres</p>
          <div className="flex gap-2 overflow-x-auto pb-2 scroll-smooth">
            {GENRES.map((genre) => (
              <motion.button
                key={genre}
                whileHover={{ scale: 1.05 }}
                whileTap={{ scale: 0.98 }}
                onClick={() => setSelectedGenre(genre)}
                className={`flex-shrink-0 rounded-full px-4 py-2 text-sm font-semibold transition-all duration-200 ${
                  selectedGenre === genre
                    ? "bg-[var(--mopo-primary)] text-white shadow-lg shadow-[var(--mopo-primary)]/30"
                    : "bg-[var(--mopo-input-bg)] text-[var(--mopo-text-secondary)] border border-[var(--mopo-border)] hover:border-[var(--mopo-primary)]/50 hover:bg-[var(--mopo-input-bg)]/80"
                }`}
              >
                {genre}
              </motion.button>
            ))}
          </div>
        </div>
      </motion.div>

      {/* Movie Grid */}
      {isLoading ? (
        <GridSkeleton />
      ) : isError ? (
        <EmptyState
          icon={Film}
          title="Couldn't load movies"
          description="Something went wrong loading the list. Please try again."
          action={{ label: "Try again", onClick: () => refetch() }}
        />
      ) : allMovies.length === 0 ? (
        <EmptyState
          icon={Film}
          title="No movies found"
          description={search ? `No results for "${search}"` : "No movies match your filters"}
          action={{ label: "Clear Filters", onClick: () => { setSearch(""); setSelectedGenre("All"); } }}
        />
      ) : (
        <AnimatePresence mode="wait">
          <motion.div
            key={`${selectedGenre}-${sortBy}-${search}`}
            variants={container}
            initial="hidden"
            animate="show"
            className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6 gap-4"
          >
            {allMovies.map((movie) => (
              <MovieCard key={movie.id} movie={movie} />
            ))}
          </motion.div>
        </AnimatePresence>
      )}

      {/* Load More */}
      {hasNextPage && (
        <div className="flex justify-center pt-4">
          <Button
            variant="secondary"
            onClick={() => fetchNextPage()}
            loading={isFetchingNextPage}
          >
            {isFetchingNextPage ? (
              <>
                <Loader2 className="h-4 w-4 animate-spin" /> Loading...
              </>
            ) : (
              <>Load More <ChevronRight className="h-4 w-4" /></>
            )}
          </Button>
        </div>
      )}
    </div>
  );
}

// useSearchParams() needs a Suspense boundary (Next.js App Router will
// refuse to prerender the page without one).
export default function DiscoverPage() {
  return (
    <Suspense fallback={<GridSkeleton />}>
      <DiscoverPageContent />
    </Suspense>
  );
}
