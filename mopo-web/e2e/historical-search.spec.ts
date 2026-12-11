import { test, expect, type Page } from "@playwright/test";

/**
 * Two-tier catalogue — search UI (worker D, Dec 11 2026).
 *
 * Contract under test (backend mocked at the route level, like
 * ott-releases.spec.ts, so no live backend is needed):
 *  - Discover browsing + featured hero query Telugu-ORIGINAL films via
 *    originalLanguage=te (never the old spoken-language language=Telugu)
 *    and, with no q, get display-tier films only.
 *  - Searching (q set) returns context_only historical records mixed
 *    with display films in API order; the UI must keep that order,
 *    render historical records with a styled placeholder poster
 *    (title + year, no broken <img>) and a "Historical record" badge,
 *    and leave display cards unchanged.
 *  - At 390px phone width nothing overflows horizontally.
 */

const POSTER =
  "data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='200' height='300'%3E%3Crect width='200' height='300' fill='%23333'/%3E%3C/svg%3E";

const DISPLAY_MOVIE = {
  id: 1,
  title: "Modern Telugu Hit",
  posterUrl: POSTER,
  genre: "Drama",
  releaseDate: "2024-05-01",
  tmdbRating: 8.1,
  visibilityTier: "display",
  qualityScore: 90,
  catalogSource: "TMDB",
  originalLanguage: "te",
};

const HISTORICAL_MOVIE = {
  id: 2,
  // Deliberately long: the placeholder + card must wrap/truncate
  // inside a ~165px-wide phone card, not push the grid sideways.
  title: "Mayabazar The Legendary Historical Telugu Classic Extended Title",
  posterUrl: null,
  genre: "Fantasy",
  releaseDate: "1957-03-27",
  visibilityTier: "context_only",
  qualityScore: 40,
  catalogSource: "WIKIDATA",
  wikidataQid: "Q000000",
  releaseStatus: "RELEASED",
  titleAliases: ["Maya Bazaar"],
  originalLanguage: "te",
};

const HISTORICAL_WITH_POSTER = {
  ...HISTORICAL_MOVIE,
  id: 3,
  title: "Old Poster Film",
  releaseDate: "1962-01-01",
  // Even if a context record carries a poster URL, the card shows the
  // placeholder (poster-less / unreliable art is the point of the tier).
  posterUrl: POSTER,
};

const FEATURED_MOVIE = { ...DISPLAY_MOVIE, id: 999, title: "Featured Telugu Film" };

function pageOf(items: unknown[]) {
  return {
    success: true,
    data: {
      items,
      page: 0,
      size: items.length,
      totalItems: items.length,
      totalPages: 1,
      hasNext: false,
      hasPrevious: false,
    },
    timestamp: "2026-12-11T00:00:00Z",
  };
}

/** Mock GET /api/v1/movies; returns the list of request URLs seen. */
async function mockMovies(page: Page): Promise<URL[]> {
  const seen: URL[] = [];
  await page.route("**/api/v1/movies*", async (route) => {
    const url = new URL(route.request().url());
    seen.push(url);
    const isFeatured = url.searchParams.get("size") === "1";
    const q = url.searchParams.get("q");
    // Simulate the backend contract: q => context_only included,
    // ranked naturally among display films; no q => display only.
    const items = isFeatured
      ? [FEATURED_MOVIE]
      : q
        ? [HISTORICAL_MOVIE, DISPLAY_MOVIE, HISTORICAL_WITH_POSTER]
        : [DISPLAY_MOVIE];
    await route.fulfill({
      status: 200,
      contentType: "application/json",
      body: JSON.stringify(pageOf(items)),
    });
  });
  return seen;
}

test.describe("Discover search — historical records", () => {
  test.use({ viewport: { width: 390, height: 844 } });

  test("search shows placeholder + Historical record badge, keeps API order, no phone overflow", async ({
    page,
  }) => {
    const seen = await mockMovies(page);

    // domcontentloaded: assertions auto-wait; "load" can time out
    // while the dev server compiles routes in parallel workers.
    await page.goto("/b2c/discover?q=Mayabazar", { waitUntil: "domcontentloaded" });

    // Both context_only records get the badge + placeholder; the
    // display film does not.
    const badges = page.getByTestId("historical-record-badge");
    await expect(badges).toHaveCount(2);
    await expect(badges.first()).toHaveText("Historical record");

    const placeholders = page.getByTestId("movie-poster-placeholder");
    await expect(placeholders).toHaveCount(2);
    await expect(placeholders.first()).toContainText("Mayabazar");
    await expect(placeholders.first()).toContainText("1957");
    // Placeholder is a styled div — no <img> inside it (no broken image).
    await expect(placeholders.first().locator("img")).toHaveCount(0);

    // Display card unchanged: real poster image, title, rating.
    await expect(page.getByAltText("Modern Telugu Hit")).toBeVisible();
    await expect(page.getByText("8.1")).toBeVisible();

    // API order preserved (hero Explore link first, then grid as returned).
    const hrefs = await page
      .locator('a[href^="/b2c/movies/"]')
      .evaluateAll((els) => els.map((el) => el.getAttribute("href")));
    expect(hrefs).toEqual([
      "/b2c/movies/999",
      "/b2c/movies/2",
      "/b2c/movies/1",
      "/b2c/movies/3",
    ]);

    // Telugu-original filter on every movies request; the spoken-
    // language param is gone; search carries q (which is what makes
    // the backend include context_only records).
    expect(seen.length).toBeGreaterThan(0);
    for (const url of seen) {
      expect(url.searchParams.get("originalLanguage")).toBe("te");
      expect(url.searchParams.has("language")).toBe(false);
    }
    expect(seen.some((u) => u.searchParams.get("q") === "Mayabazar")).toBe(true);

    // 390px phone width: no horizontal overflow, badge on-screen.
    const overflow = await page.evaluate(() => ({
      scrollWidth: document.documentElement.scrollWidth,
      innerWidth: window.innerWidth,
    }));
    expect(overflow.scrollWidth).toBeLessThanOrEqual(overflow.innerWidth + 1);
    const badgeBox = await badges.first().boundingBox();
    expect(badgeBox).not.toBeNull();
    expect(badgeBox!.x).toBeGreaterThanOrEqual(0);
    expect(badgeBox!.x + badgeBox!.width).toBeLessThanOrEqual(390);
    // Badge text is fully shown, not clipped by the truncate guard.
    const badgeClipped = await badges
      .first()
      .evaluate((el) => el.scrollWidth > el.clientWidth + 1);
    expect(badgeClipped).toBe(false);
  });

  test("browsing without q shows display films only, no historical badge", async ({ page }) => {
    const seen = await mockMovies(page);

    await page.goto("/b2c/discover", { waitUntil: "domcontentloaded" });

    await expect(page.getByAltText("Modern Telugu Hit")).toBeVisible();
    await expect(page.getByTestId("historical-record-badge")).toHaveCount(0);
    await expect(page.getByTestId("movie-poster-placeholder")).toHaveCount(0);
    for (const url of seen) {
      expect(url.searchParams.get("originalLanguage")).toBe("te");
      expect(url.searchParams.has("language")).toBe(false);
      expect(url.searchParams.has("q")).toBe(false);
    }
  });
});
