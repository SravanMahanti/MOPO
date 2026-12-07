import { test, expect } from "@playwright/test";

/**
 * NB-3 regression tests (fix round 5).
 *
 * Unrated movies (tmdbRating 0.0, voteCount 0, runtimeMinutes 0 in the DB)
 * rendered a rating of "0" on Discover cards and "00" on the Mahaveer Karna
 * detail header, while the same page's ratings section correctly said
 * "— / 10" and "No ratings yet".
 *
 * Root cause: the React `{number && <JSX/>}` gotcha. `{0 && <Badge/>}`
 * evaluates to `0`, and React renders the number 0 as the text "0" — the
 * falsy check hides the badge but leaks the "0" as a bare text node.
 * Mahaveer Karna has BOTH tmdbRating 0 and runtimeMinutes 0, so its header
 * rendered "0" + "0" = "00". The homepage rails were already correct
 * because they use a ternary (`tmdbRating ? ... : null`), which renders
 * nothing for 0.
 *
 * Fix: every numeric guard on a rating / vote-count / runtime now uses an
 * explicit `> 0` check, so an unrated movie shows NO number at all — not
 * "0", not "00", not "0.0". Rated movies are unchanged.
 *
 * The backend is mocked at the route level so these tests prove the
 * frontend behaviour without a running backend.
 */

const UNRATED = {
  id: 101,
  title: "Unrated Film",
  description: "A film nobody has rated yet.",
  posterUrl: null,
  trailerUrl: null,
  genre: "Action",
  language: "Telugu",
  director: "Test Director",
  cast: "Test Actor",
  releaseDate: "2026-12-04",
  runtimeMinutes: 0,
  certification: null,
  bannerUrl: null,
  tagline: null,
  tmdbRating: 0,
  tmdbVoteCount: 0,
  popularity: 1,
};

const RATED = {
  id: 102,
  title: "Rated Film",
  description: "A film with a real TMDB rating.",
  posterUrl: null,
  trailerUrl: null,
  genre: "Drama",
  language: "Telugu",
  director: "Test Director",
  cast: "Test Actor",
  releaseDate: "2026-11-20",
  runtimeMinutes: 130,
  certification: null,
  bannerUrl: null,
  tagline: null,
  tmdbRating: 7.5,
  tmdbVoteCount: 120,
  popularity: 9,
};

const MOVIES_PAGE = (items: unknown[]) => ({
  success: true,
  data: {
    items,
    page: 0,
    size: 18,
    totalItems: items.length,
    totalPages: 1,
    hasNext: false,
    hasPrevious: false,
  },
  timestamp: "2026-12-06T00:00:00Z",
});

const MAHAVEER_BUNDLE = {
  success: true,
  data: {
    movie: {
      ...UNRATED,
      id: 314,
      title: "Mahaveer Karna",
      tagline: "Born a Hero Destined Legend",
      genre: "Action, Drama, Adventure",
      director: "Ramesh Varma",
      cast: "RL Raghava Lawrence",
      releaseDate: "2026-12-04",
      runtimeMinutes: 0,
      tmdbRating: 0,
      tmdbVoteCount: 0,
    },
    reviews: [],
    reviewCount: 0,
    averageRating: 0,
    comments: [],
    isFavorited: false,
    isInWatchlist: false,
    userReview: null,
  },
  timestamp: "2026-12-06T00:00:00Z",
};

test.describe("NB-3: unrated movies show no rating number", () => {
  test("Discover cards: unrated movie shows no badge, rated movie keeps its 7.5", async ({
    page,
  }) => {
    // Rated first so the hero is the rated film; the grid then holds both.
    await page.route("**/api/v1/movies*", async (route) => {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify(MOVIES_PAGE([RATED, UNRATED])),
      });
    });

    await page.goto("/b2c/discover");
    const grid = page.locator("div.grid.gap-4", {
      has: page.locator('a[href="/b2c/movies/101"]'),
    });
    await expect(grid.locator('a[href="/b2c/movies/101"]')).toBeVisible();
    await expect(grid.locator('a[href="/b2c/movies/102"]')).toBeVisible();

    // The unrated card must have NO rating badge at all. Before the fix the
    // `{tmdbRating && <Badge/>}` guard leaked a bare "0" text node here.
    const unratedCard = grid.locator('a[href="/b2c/movies/101"]');
    await expect(unratedCard.locator(".absolute.top-2.right-2")).toHaveCount(0);
    const unratedText = await unratedCard.innerText();
    expect(unratedText).not.toMatch(/(^|\s)0(\s|$)/);

    // The rated card is unchanged: its badge still shows 7.5.
    const ratedCard = grid.locator('a[href="/b2c/movies/102"]');
    await expect(ratedCard.locator(".absolute.top-2.right-2")).toHaveCount(1);
    await expect(ratedCard.locator(".absolute.top-2.right-2")).toContainText("7.5");
    await expect(page.getByText("Application error")).toHaveCount(0);
  });

  test("Mahaveer Karna header: no '00', full date, ratings section says none yet", async ({
    page,
  }) => {
    await page.route("**/api/v1/movies/314", async (route) => {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify(MAHAVEER_BUNDLE),
      });
    });
    await page.route("**/api/v1/movies/314/rating", async (route) => {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({
          success: true,
          data: { average: 0, voteCount: 0, myRating: null },
          timestamp: "2026-12-06T00:00:00Z",
        }),
      });
    });
    await page.route("**/api/v1/movies/314/box-office", async (route) => {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({ success: true, data: null, timestamp: "2026-12-06T00:00:00Z" }),
      });
    });
    await page.route("**/api/v1/movies/314/trivia", async (route) => {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({ success: true, data: [], timestamp: "2026-12-06T00:00:00Z" }),
      });
    });
    await page.route("**/api/v1/movies/314/quotes", async (route) => {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({ success: true, data: [], timestamp: "2026-12-06T00:00:00Z" }),
      });
    });
    await page.route("**/api/v1/recommendations/movies/314/similar", async (route) => {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({ success: true, data: [], timestamp: "2026-12-06T00:00:00Z" }),
      });
    });

    await page.goto("/b2c/movies/314");
    await expect(page.locator("h1", { hasText: "Mahaveer Karna" })).toBeVisible();

    // The header meta row (rating · runtime · date) must show the full date
    // and no "00": before the fix the rating guard leaked "0" and the
    // runtime guard leaked "0", rendering "00" next to the date.
    const headerMeta = page.locator("h1 + div");
    await expect(headerMeta).toContainText("4 Dec 2026");
    await expect(headerMeta).not.toContainText("00");
    await expect(headerMeta).not.toContainText("0 min");

    // The ratings section itself is unchanged and correct.
    await expect(page.getByText("No ratings yet")).toBeVisible();
    await expect(page.getByText("Application error")).toHaveCount(0);
  });
});
