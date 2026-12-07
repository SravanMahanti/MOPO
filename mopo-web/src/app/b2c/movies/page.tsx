import { redirect } from "next/navigation";

/**
 * NB-1: /b2c/movies is the natural URL for the movies list (detail pages
 * live under it), but the browser lives at /b2c/discover — so the bare
 * list URL 404'd. Redirect to Discover instead, preserving the sort
 * intent when one was given (?sort=newest -> Latest, ?sort=rating ->
 * Top Rated, anything else -> Popular).
 */
export default function MoviesListPage({
  searchParams,
}: {
  searchParams: { sort?: string };
}) {
  const sort = searchParams?.sort;
  const discoverSort =
    sort === "newest" ? "latest" : sort === "rating" ? "rating" : sort === "popular" ? "popular" : null;
  redirect(discoverSort ? `/b2c/discover?sort=${discoverSort}` : "/b2c/discover");
}
