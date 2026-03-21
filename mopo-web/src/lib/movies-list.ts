import { api } from "@/lib/api";
import type { ApiResponse, Movie, PagedResponse } from "@/lib/types";

/**
 * GET /api/v1/movies returns ApiResponse<PagedResponse<Movie>> — use .data.items, not .data.
 * Backend caps page size at 36; we page until no more items.
 */
export async function fetchAllMoviesForSelect(maxPages = 15): Promise<Movie[]> {
  const out: Movie[] = [];
  for (let page = 0; page < maxPages; page++) {
    const res = await api.get<ApiResponse<PagedResponse<Movie>>>("/api/v1/movies", {
      params: { page, size: 36, sort: "popular" },
    });
    const items = res.data?.items ?? [];
    if (items.length === 0) break;
    out.push(...items);
    if (!res.data?.hasNext) break;
  }
  return out;
}
