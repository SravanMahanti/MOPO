import { test, expect } from "@playwright/test";

/**
 * Videos & interviews rail (fix round 6, Sravan Dec 7).
 *
 * Sravan's report: on the Idupu Kayitham detail page the "Videos &
 * interviews" section showed only ONE card (the trailer) and there was
 * no way to scroll right to other videos.
 *
 * Investigation (Dec 7, live API):
 * - The backend already returns ALL TMDB video types: TmdbService
 *   .getMovieVideos filters only by site=YouTube, official-first then
 *   newest. RRR live proof: /api/v1/movies/635/videos returns 10+
 *   videos across Featurette / Trailer / Clip / Teaser.
 * - Idupu Kayitham genuinely has only ONE TMDB video today: the
 *   trailer (key OXzG2r75T7I, published 2026-12-05); /content is empty.
 *   So the single card for that movie is faithful to the data — there
 *   is nothing else from TMDB to show. No interview exists in
 *   MovieContent for any movie checked (RRR content = only the "Audit
 *   teaser" TEST row; Idupu = none). Interviews surface automatically
 *   when a studio/admin pastes one via Add Video (INTERVIEW type).
 * - The real bug was the LAYOUT: the section rendered a vertical grid
 *   (1 col on phones, 2–3 on desktop). A movie with many videos buried
 *   them down the page, and a movie with one video showed a single
 *   full-width card with no hint of anything else. There was no
 *   horizontal scrolling at all.
 *
 * Fix: the section is now a horizontally scrollable rail — swipe on
 * phones, arrow buttons on desktop — with every video type shown and
 * its type badge. Card design and inline YouTube play are unchanged.
 * Nothing is fabricated: when TMDB has one video, the rail shows one
 * card.
 *
 * The backend is mocked at the route level so these tests prove the
 * frontend behaviour without a running backend.
 */

const MAHAVEER = {
  id: 314,
  title: "Mahaveer Karna",
  description: "Based on the Mahabharata.",
  posterUrl: "https://image.tmdb.org/t/p/w500/AkNUpyCIPfr5E57jDrTYJouqXL5.jpg",
  trailerUrl: null,
  genre: "Action, Drama, Adventure",
  language: "Telugu",
  director: "Ramesh Varma",
  cast: "Raghava Lawrence",
  releaseDate: "2026-12-04",
  runtimeMinutes: 0,
  certification: null,
  bannerUrl: null,
  tagline: "Born a Hero Destined Legend",
  tmdbRating: 0,
  tmdbVoteCount: 0,
  popularity: 1,
};

const detailBundle = {
  success: true,
  data: {
    movie: { ...MAHAVEER },
    reviews: [],
    reviewCount: 0,
    averageRating: 0,
    comments: [],
    isFavorited: false,
    isInWatchlist: false,
    userReview: null,
  },
  timestamp: "2026-12-07T00:00:00Z",
};

const EMPTY_LIST = {
  success: true,
  data: [],
  timestamp: "2026-12-07T00:00:00Z",
};

/** TMDB fixture: every video type, official-first then newest. */
const TMDB_VIDEOS = [
  { key: "TRAILER1", name: "Main Trailer", type: "Trailer", official: true, publishedAt: "2026-12-01T00:00:00.000Z", site: "YouTube" },
  { key: "TEASER1", name: "First Look Teaser", type: "Teaser", official: true, publishedAt: "2026-11-01T00:00:00.000Z", site: "YouTube" },
  { key: "CLIP1", name: "Fight Clip", type: "Clip", official: true, publishedAt: "2026-10-15T00:00:00.000Z", site: "YouTube" },
  { key: "BTS1", name: "Making Of", type: "Behind the Scenes", official: true, publishedAt: "2026-10-01T00:00:00.000Z", site: "YouTube" },
  { key: "FEAT1", name: "Oscar Featurette", type: "Featurette", official: true, publishedAt: "2026-09-01T00:00:00.000Z", site: "YouTube" },
];

/** Producer-pasted content: an interview and a song (MovieContent). */
const CONTENT_ROWS = [
  {
    id: 101,
    movieId: 314,
    movieTitle: "Mahaveer Karna",
    type: "INTERVIEW",
    platform: "YOUTUBE",
    title: "Hero Interview",
    url: "https://www.youtube.com/watch?v=INTERVIEW1",
    youtubeKey: "INTERVIEW1",
    source: "Studio",
    verifiedActor: true,
    addedById: 7,
    createdAt: "2026-12-06T00:00:00.000Z",
  },
  {
    id: 102,
    movieId: 314,
    movieTitle: "Mahaveer Karna",
    type: "SONG",
    platform: "YOUTUBE",
    title: "Title Song",
    url: "https://www.youtube.com/watch?v=SONG1",
    youtubeKey: "SONG1",
    source: "Studio",
    verifiedActor: false,
    addedById: 7,
    createdAt: "2026-12-05T00:00:00.000Z",
  },
];

async function mockDetailPage(
  page: import("@playwright/test").Page,
  videos: unknown[],
  content: unknown[],
) {
  await page.route("**/api/v1/movies/314", async (route) => {
    await route.fulfill({
      status: 200,
      contentType: "application/json",
      body: JSON.stringify(detailBundle),
    });
  });
  for (const path of ["similar", "rating", "box-office", "trivia", "quotes"]) {
    await page.route(`**/api/v1/movies/314/${path}`, async (route) => {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify(EMPTY_LIST),
      });
    });
  }
  await page.route("**/api/v1/recommendations/movies/314/similar", async (route) => {
    await route.fulfill({
      status: 200,
      contentType: "application/json",
      body: JSON.stringify(EMPTY_LIST),
    });
  });
  await page.route("**/api/v1/movies/314/videos", async (route) => {
    await route.fulfill({
      status: 200,
      contentType: "application/json",
      body: JSON.stringify({ success: true, data: videos, timestamp: "2026-12-07T00:00:00Z" }),
    });
  });
  await page.route("**/api/v1/movies/314/content", async (route) => {
    await route.fulfill({
      status: 200,
      contentType: "application/json",
      body: JSON.stringify({ success: true, data: content, timestamp: "2026-12-07T00:00:00Z" }),
    });
  });
}

test.describe("Videos & interviews rail", () => {
  test("all video types show with badges, and scrolling right reveals the last card", async ({
    page,
  }) => {
    await mockDetailPage(page, TMDB_VIDEOS, CONTENT_ROWS);

    await page.goto("/b2c/movies/314");
    await expect(page.locator("h1", { hasText: "Mahaveer Karna" })).toBeVisible();
    await expect(
      page.getByRole("heading", { name: "Videos & interviews" }),
    ).toBeVisible();

    // Every type gets a card with its badge — producer content first
    // (interview, song), then TMDB types. "Behind the Scenes" renders
    // as the BTS badge.
    for (const title of [
      "Main Trailer",
      "First Look Teaser",
      "Fight Clip",
      "Making Of",
      "Oscar Featurette",
      "Hero Interview",
      "Title Song",
    ]) {
      await expect(page.getByText(title, { exact: true })).toBeVisible();
    }
    for (const badge of ["Trailer", "Teaser", "Clip", "BTS", "Featurette", "Interview", "Song"]) {
      await expect(page.getByText(badge, { exact: true }).first()).toBeVisible();
    }
    await expect(page.getByText("7 videos")).toBeVisible();

    // The rail actually overflows horizontally (before the fix this was
    // a vertical grid with no horizontal scroll at all).
    const rail = page.getByTestId("videos-rail");
    await expect(rail).toBeVisible();
    const overflow = await rail.evaluate(
      (el) => ({ scrollWidth: el.scrollWidth, clientWidth: el.clientWidth, scrollLeft: el.scrollLeft }),
    );
    expect(overflow.scrollWidth).toBeGreaterThan(overflow.clientWidth);
    expect(overflow.scrollLeft).toBe(0);

    // The right arrow scrolls the rail; the last card comes into view.
    await page.getByRole("button", { name: "Scroll videos right" }).click();
    await expect
      .poll(async () => rail.evaluate((el) => el.scrollLeft))
      .toBeGreaterThan(0);
    await rail.evaluate((el) => el.scrollTo({ left: el.scrollWidth, behavior: "instant" as ScrollBehavior }));
    const lastCard = page.getByText("Title Song", { exact: true });
    const railBox = await rail.boundingBox();
    const cardBox = await lastCard.boundingBox();
    expect(railBox).not.toBeNull();
    expect(cardBox).not.toBeNull();
    if (railBox && cardBox) {
      expect(cardBox.x + cardBox.width).toBeLessThanOrEqual(railBox.x + railBox.width + 1);
    }

    // Inline play still works on a rail card.
    await rail.evaluate((el) => el.scrollTo({ left: 0, behavior: "instant" as ScrollBehavior }));
    await page.getByRole("button", { name: "Play Main Trailer" }).click();
    await expect(page.locator('iframe[title="Main Trailer"]')).toBeVisible();

    await expect(page.getByText("Application error")).toHaveCount(0);
  });

  test("a movie with only a trailer shows one card and no scroll arrows (Idupu Kayitham case)", async ({
    page,
  }) => {
    // Live TMDB state for Idupu Kayitham, Dec 7: exactly one video.
    await mockDetailPage(
      page,
      [
        {
          key: "OXzG2r75T7I",
          name: "Idupu Kayitham Trailer",
          type: "Trailer",
          official: false,
          publishedAt: "2026-12-05T11:30:04.000Z",
          site: "YouTube",
        },
      ],
      [],
    );

    await page.goto("/b2c/movies/314");
    await expect(
      page.getByRole("heading", { name: "Videos & interviews" }),
    ).toBeVisible();
    await expect(page.getByText("Idupu Kayitham Trailer", { exact: true })).toBeVisible();
    await expect(page.getByText("1 video")).toBeVisible();
    // Nothing to scroll to: no arrow buttons, rail does not overflow.
    await expect(page.getByRole("button", { name: "Scroll videos right" })).toHaveCount(0);
    await expect(page.getByRole("button", { name: "Scroll videos left" })).toHaveCount(0);
    const rail = page.getByTestId("videos-rail");
    const overflow = await rail.evaluate((el) => ({
      scrollWidth: el.scrollWidth,
      clientWidth: el.clientWidth,
    }));
    expect(overflow.scrollWidth).toBeLessThanOrEqual(overflow.clientWidth + 1);

    await expect(page.getByText("Application error")).toHaveCount(0);
  });
});
