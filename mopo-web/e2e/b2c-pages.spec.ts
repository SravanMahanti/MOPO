import { test, expect } from "@playwright/test";
import { loginAsB2C, getAuthTokens } from "./helpers/auth";
import { reportBug } from "./helpers/bug-reporter";
import {
  createPageContext,
  navigateAndWait,
  checkForCrash,
  clickAndCheck,
  fillAndCheck,
  selectFirstRealOption,
  selectAndCheck,
  reportConsoleErrors,
  reportNetworkFailures,
  checkNotStuckLoading,
  type PageContext,
} from "./helpers/page-tester";

test.describe("B2C Deep Interaction Tests", () => {
  let b2cToken = "";

  test.beforeAll(async () => {
    try {
      const tokens = await getAuthTokens();
      b2cToken = tokens.b2cToken;
    } catch {
      reportBug({
        severity: "CRITICAL",
        category: "AUTH",
        page: "/api/v1/auth/login",
        title: "Cannot authenticate B2C user — backend may be down",
        description: "Failed to get auth tokens. Is the backend running on port 8081?",
      });
    }
  });

  async function setup(page: Parameters<Parameters<typeof test>[1]>[0]["page"], route: string, label: string) {
    if (b2cToken) await loginAsB2C(page, b2cToken);
    const ctx = createPageContext(page, route, label);
    const ok = await navigateAndWait(ctx);
    return { ctx, ok };
  }

  // ─────────────────── HOME ───────────────────
  test("B2C Home — load and interact", async ({ page }) => {
    const { ctx, ok } = await setup(page, "/b2c", "B2C Home");
    if (!ok) return;
    await checkForCrash(ctx, "Check page load");
    await clickAndCheck(ctx, "See All", { text: /See All/i });
    reportConsoleErrors(ctx);
    reportNetworkFailures(ctx);
  });

  // ─────────────────── DISCOVER ───────────────────
  test("Discover — search, filter genres, sort, click movie", async ({ page }) => {
    const { ctx, ok } = await setup(page, "/b2c/discover", "Discover");
    if (!ok) return;
    await checkForCrash(ctx, "Check page load");

    await fillAndCheck(ctx, "Search movies", "Pushpa", {
      placeholder: "Search movies, genres, actors...",
    });
    await page.waitForTimeout(2000);
    await checkForCrash(ctx, "After search");

    const clearBtn = page.locator("button").filter({ hasText: "" }).locator("svg").first();
    if (await clearBtn.isVisible().catch(() => false)) {
      await clearBtn.click().catch(() => {});
      await page.waitForTimeout(1000);
    }

    const genres = ["Action", "Drama", "Comedy", "Horror", "Sci-Fi", "Romance"];
    for (const genre of genres) {
      const genreBtn = page.locator("button").filter({ hasText: genre }).first();
      if (await genreBtn.isVisible().catch(() => false)) {
        await genreBtn.click();
        await page.waitForTimeout(1500);
        await checkForCrash(ctx, `After clicking genre "${genre}"`);
        break;
      }
    }

    const allBtn = page.locator("button").filter({ hasText: "All" }).first();
    if (await allBtn.isVisible().catch(() => false)) {
      await allBtn.click();
      await page.waitForTimeout(1000);
    }

    const sortSelect = page.locator("select").first();
    if (await sortSelect.isVisible().catch(() => false)) {
      await sortSelect.selectOption({ index: 1 });
      await page.waitForTimeout(1500);
      await checkForCrash(ctx, "After changing sort");
      await sortSelect.selectOption({ index: 2 });
      await page.waitForTimeout(1500);
      await checkForCrash(ctx, "After changing sort again");
    }

    await clickAndCheck(ctx, "Load More", { text: /Load More/i, waitMs: 3000 });
    await checkForCrash(ctx, "After Load More");

    const movieCard = page.locator("a[href*='/movies/'], a[href*='/b2c/movies/']").first();
    if (await movieCard.isVisible().catch(() => false)) {
      await movieCard.click();
      await page.waitForTimeout(3000);
      await checkForCrash(ctx, "After clicking movie card");
    }

    reportConsoleErrors(ctx);
    reportNetworkFailures(ctx);
  });

  // ─────────────────── MOVIE DETAIL ───────────────────
  test("Movie Detail — review, star rating, comment", async ({ page }) => {
    const { ctx } = await setup(page, "/b2c/discover", "Movie Detail");

    const movieLink = page.locator("a[href*='/movies/'], a[href*='/b2c/movies/']").first();
    if (await movieLink.isVisible({ timeout: 8000 }).catch(() => false)) {
      await movieLink.click();
      await page.waitForTimeout(3000);
    } else {
      ctx.steps.push("No movie links found on discover — skipping detail test");
      return;
    }

    await checkForCrash(ctx, "Movie detail page loaded");

    await clickAndCheck(ctx, "Add to Watchlist", { text: /Watchlist/i });
    await clickAndCheck(ctx, "Favorite", {
      selector: "button:has(svg)",
      waitMs: 2000,
    });

    const stars = await page.locator("button[type='button']").all();
    const starButtons = [];
    for (const s of stars) {
      const ariaLabel = await s.getAttribute("aria-label").catch(() => "");
      const svgInside = await s.locator("svg").count().catch(() => 0);
      if (svgInside > 0 || ariaLabel?.toLowerCase().includes("star")) {
        starButtons.push(s);
      }
    }
    if (starButtons.length >= 4) {
      ctx.steps.push("Click 4th star for rating");
      await starButtons[3].click().catch(() => {});
      await page.waitForTimeout(1000);
      await checkForCrash(ctx, "After star rating");
    }

    await fillAndCheck(ctx, "Review text", "This is an automated test review from Playwright deep interaction tests.", {
      selector: "textarea",
    });
    await clickAndCheck(ctx, "Post Review", { text: /Post Review/i, waitMs: 4000 });
    await checkForCrash(ctx, "After posting review");

    await fillAndCheck(ctx, "Comment", "Automated test comment", {
      placeholder: "Share your thoughts...",
    });
    const commentInput = page.getByPlaceholder("Share your thoughts...").first();
    if (await commentInput.isVisible().catch(() => false)) {
      await commentInput.press("Enter");
      await page.waitForTimeout(2000);
      await checkForCrash(ctx, "After posting comment");
    }

    reportConsoleErrors(ctx);
    reportNetworkFailures(ctx);
  });

  // ─────────────────── WATCHLIST ───────────────────
  test("Watchlist — load, sort, remove", async ({ page }) => {
    const { ctx, ok } = await setup(page, "/b2c/watchlist", "Watchlist");
    if (!ok) return;
    await checkForCrash(ctx, "Check page load");

    const sortSelect = page.locator("select").first();
    if (await sortSelect.isVisible().catch(() => false)) {
      const options = await sortSelect.locator("option").all();
      for (let i = 0; i < Math.min(options.length, 3); i++) {
        await sortSelect.selectOption({ index: i });
        await page.waitForTimeout(1000);
        await checkForCrash(ctx, `After sorting option ${i}`);
      }
    }

    const removeBtn = page.locator("button[title='Remove from watchlist']").first();
    if (await removeBtn.isVisible().catch(() => false)) {
      ctx.steps.push("Click remove from watchlist");
    }

    reportConsoleErrors(ctx);
    reportNetworkFailures(ctx);
  });

  // ─────────────────── FAVORITES ───────────────────
  test("Favorites — load and check", async ({ page }) => {
    const { ctx, ok } = await setup(page, "/b2c/favorites", "Favorites");
    if (!ok) return;
    await checkForCrash(ctx, "Check page load");
    reportConsoleErrors(ctx);
    reportNetworkFailures(ctx);
  });

  // ─────────────────── PROFILE ───────────────────
  test("Profile — edit name, bio, genres, save", async ({ page }) => {
    const { ctx, ok } = await setup(page, "/b2c/profile", "Profile");
    if (!ok) return;
    await checkForCrash(ctx, "Check page load");

    await clickAndCheck(ctx, "Edit", { text: /Edit/i });
    await checkForCrash(ctx, "After clicking Edit");

    const nameInput = page.locator("input").first();
    if (await nameInput.isVisible().catch(() => false)) {
      await nameInput.fill("Test User");
      await page.waitForTimeout(500);
    }

    const bioTextarea = page.locator("textarea").first();
    if (await bioTextarea.isVisible().catch(() => false)) {
      await bioTextarea.fill("Automated test bio from Playwright");
      await page.waitForTimeout(500);
    }

    const genreButtons = page.locator("button").filter({ hasText: /Action|Drama|Comedy|Horror/i });
    const genreCount = await genreButtons.count();
    for (let i = 0; i < Math.min(genreCount, 3); i++) {
      await genreButtons.nth(i).click().catch(() => {});
      await page.waitForTimeout(300);
    }

    await clickAndCheck(ctx, "Save", { text: /Save/i, waitMs: 4000 });
    await checkForCrash(ctx, "After saving profile");

    reportConsoleErrors(ctx);
    reportNetworkFailures(ctx);
  });

  // ─────────────────── STATS ───────────────────
  test("Watch Stats — log movie flow", async ({ page }) => {
    const { ctx, ok } = await setup(page, "/b2c/stats", "Watch Stats");
    if (!ok) return;
    await checkForCrash(ctx, "Check page load");

    await clickAndCheck(ctx, "Search & Log", { text: /Search|Log/i });
    await checkForCrash(ctx, "After opening log panel");

    const searchInput = page.getByPlaceholder("Search movies...").first();
    if (await searchInput.isVisible().catch(() => false)) {
      await searchInput.fill("Pushpa");
      await page.waitForTimeout(1500);
      await checkForCrash(ctx, "After searching movie to log");

      await clickAndCheck(ctx, "Log Movie", { text: /Log Movie/i, waitMs: 4000 });
      await checkForCrash(ctx, "After logging movie");
    }

    reportConsoleErrors(ctx);
    reportNetworkFailures(ctx);
  });

  // ─────────────────── NOTIFICATIONS ───────────────────
  test("Notifications — load and mark read", async ({ page }) => {
    const { ctx, ok } = await setup(page, "/b2c/notifications", "Notifications");
    if (!ok) return;
    await checkForCrash(ctx, "Check page load");

    await clickAndCheck(ctx, "Mark All Read", { text: /Mark All Read/i, waitMs: 3000 });
    await checkForCrash(ctx, "After marking all read");

    reportConsoleErrors(ctx);
    reportNetworkFailures(ctx);
  });

  // ─────────────────── COMMUNITY ───────────────────
  test("Community — tabs, create poll, create discussion, vote", async ({ page }) => {
    const { ctx, ok } = await setup(page, "/b2c/community", "Community");
    if (!ok) return;
    await checkForCrash(ctx, "Check page load");

    const tabs = ["Polls", "Discussions", "Fan Theories"];
    for (const tab of tabs) {
      const tabBtn = page.locator("button").filter({ hasText: tab }).first();
      if (await tabBtn.isVisible().catch(() => false)) {
        await tabBtn.click();
        await page.waitForTimeout(2000);
        await checkForCrash(ctx, `After clicking "${tab}" tab`);
      }
    }

    const pollsTab = page.locator("button").filter({ hasText: "Polls" }).first();
    if (await pollsTab.isVisible().catch(() => false)) {
      await pollsTab.click();
      await page.waitForTimeout(1000);
    }

    const voteOption = page.locator("button").filter({ hasText: /^(?!Polls|Discussions|Fan|Create|Add|Post|Share|Cancel|X|Close).{2,}/ }).first();
    if (await voteOption.isVisible().catch(() => false)) {
      ctx.steps.push("Attempt to vote on a poll option");
    }

    await clickAndCheck(ctx, "Create Poll", { text: /Create Poll/i });
    await checkForCrash(ctx, "After clicking Create Poll");

    const questionInput = page.getByPlaceholder(/question/i).first();
    if (await questionInput.isVisible().catch(() => false)) {
      await questionInput.fill("Best movie of 2025?");
      await page.waitForTimeout(500);

      const optionInputs = await page.getByPlaceholder(/Option/i).all();
      const testOptions = ["Pushpa 2", "RRR 2", "Salaar Part 2"];
      for (let i = 0; i < Math.min(optionInputs.length, testOptions.length); i++) {
        await optionInputs[i].fill(testOptions[i]).catch(() => {});
      }

      await clickAndCheck(ctx, "Add Option", { text: /Add Option/i });

      const submitPoll = page.getByRole("button", { name: /Create Poll/i }).last();
      if (await submitPoll.isVisible().catch(() => false)) {
        await submitPoll.click();
        await page.waitForTimeout(3000);
        await checkForCrash(ctx, "After submitting poll");
      }
    }

    await clickAndCheck(ctx, "Create Discussion", { text: /Create Discussion/i });
    await checkForCrash(ctx, "After clicking Create Discussion");

    const titleInput = page.locator("input").filter({ hasText: "" }).first();
    if (await titleInput.isVisible().catch(() => false)) {
      const allInputs = await page.locator("input[type='text'], input:not([type])").all();
      if (allInputs.length > 0) {
        await allInputs[0].fill("Test Discussion Title").catch(() => {});
      }
    }

    const discussionTextarea = page.getByPlaceholder(/mind/i).first();
    if (await discussionTextarea.isVisible().catch(() => false)) {
      await discussionTextarea.fill("This is an automated test discussion.");
      await clickAndCheck(ctx, "Post Discussion", { text: /Post Discussion/i, waitMs: 3000 });
      await checkForCrash(ctx, "After posting discussion");
    }

    reportConsoleErrors(ctx);
    reportNetworkFailures(ctx);
  });

  // ─────────────────── CAMPAIGNS ───────────────────
  test("B2C Campaigns — load and click campaign", async ({ page }) => {
    const { ctx, ok } = await setup(page, "/b2c/campaigns", "B2C Campaigns");
    if (!ok) return;
    await checkForCrash(ctx, "Check page load");

    const campaignLink = page.locator("a[href*='/campaigns/']").first();
    if (await campaignLink.isVisible().catch(() => false)) {
      await campaignLink.click();
      await page.waitForTimeout(3000);
      await checkForCrash(ctx, "After clicking campaign card");

      const completeBtn = page.getByRole("button", { name: /Complete/i }).first();
      if (await completeBtn.isVisible().catch(() => false)) {
        await completeBtn.click();
        await page.waitForTimeout(3000);
        await checkForCrash(ctx, "After clicking Complete action");
      }

      const copyBtn = page.getByRole("button", { name: /Copy/i }).first();
      if (await copyBtn.isVisible().catch(() => false)) {
        await copyBtn.click();
        await page.waitForTimeout(1000);
        await checkForCrash(ctx, "After clicking Copy referral");
      }
    }

    reportConsoleErrors(ctx);
    reportNetworkFailures(ctx);
  });

  // ─────────────────── LISTS ───────────────────
  test("Lists — create list, search, like", async ({ page }) => {
    const { ctx, ok } = await setup(page, "/b2c/lists", "Movie Lists");
    if (!ok) return;
    await checkForCrash(ctx, "Check page load");

    await fillAndCheck(ctx, "Search lists", "test", { placeholder: "Search lists..." });
    await checkForCrash(ctx, "After searching lists");

    await clickAndCheck(ctx, "Create New List", { text: /Create New List/i });
    await checkForCrash(ctx, "After clicking Create New List");

    const listTitleInput = page.getByPlaceholder(/Best Sci-Fi/i).first();
    if (await listTitleInput.isVisible().catch(() => false)) {
      await listTitleInput.fill("Playwright Test List");

      const descTextarea = page.locator("textarea").first();
      if (await descTextarea.isVisible().catch(() => false)) {
        await descTextarea.fill("Automated test list description");
      }

      await clickAndCheck(ctx, "Create List submit", { text: /Create List/i, waitMs: 4000 });
      await checkForCrash(ctx, "After creating list");
    }

    reportConsoleErrors(ctx);
    reportNetworkFailures(ctx);
  });

  // ─────────────────── LEADERBOARD ───────────────────
  test("Leaderboard — load", async ({ page }) => {
    const { ctx, ok } = await setup(page, "/b2c/leaderboard", "Leaderboard");
    if (!ok) return;
    await checkForCrash(ctx, "Check page load");
    reportConsoleErrors(ctx);
    reportNetworkFailures(ctx);
  });

  // ─────────────────── REWARDS ───────────────────
  test("Rewards — load and attempt redeem", async ({ page }) => {
    const { ctx, ok } = await setup(page, "/b2c/rewards", "Rewards");
    if (!ok) return;
    await checkForCrash(ctx, "Check page load");

    const redeemBtn = page.getByRole("button", { name: /Redeem/i }).first();
    if (await redeemBtn.isVisible().catch(() => false)) {
      const isDisabled = await redeemBtn.isDisabled().catch(() => false);
      if (!isDisabled) {
        await redeemBtn.click();
        await page.waitForTimeout(3000);
        await checkForCrash(ctx, "After clicking Redeem");
      }
    }

    reportConsoleErrors(ctx);
    reportNetworkFailures(ctx);
  });

  // ─────────────────── AI: MOOD JOURNEY ───────────────────
  test("AI Mood Journey — enter mood, click quick moods, generate", async ({ page }) => {
    const { ctx, ok } = await setup(page, "/b2c/ai/mood-journey", "AI Mood Journey");
    if (!ok) return;
    await checkForCrash(ctx, "Check page load");

    const moodTextarea = page.locator("textarea").first();
    if (await moodTextarea.isVisible().catch(() => false)) {
      await moodTextarea.fill("I am feeling excited about new movie releases");
      await page.waitForTimeout(500);
    }

    // Blur textarea first so it doesn't intercept pointer events on mood buttons
    await page.keyboard.press("Tab").catch(() => {});
    await page.waitForTimeout(300);

    const quickMoods = ["Happy", "Excited", "Bored"];
    for (const mood of quickMoods) {
      const btn = page.locator("button").filter({ hasText: mood }).first();
      if (await btn.isVisible().catch(() => false)) {
        await btn.scrollIntoViewIfNeeded().catch(() => {});
        await btn.click({ force: true });
        await page.waitForTimeout(500);
        await checkForCrash(ctx, `After clicking quick mood "${mood}"`);
        break;
      }
    }

    await clickAndCheck(ctx, "Generate", { text: /Generate/i, waitMs: 8000 });
    await checkNotStuckLoading(ctx, 15000);
    await checkForCrash(ctx, "After generating mood journey");

    reportConsoleErrors(ctx);
    reportNetworkFailures(ctx);
  });

  // ─────────────────── AI: SPOILER SHIELD ───────────────────
  test("AI Spoiler Shield — check text, switch tabs, check movie reviews", async ({ page }) => {
    const { ctx, ok } = await setup(page, "/b2c/ai/spoiler-shield", "AI Spoiler Shield");
    if (!ok) return;
    await checkForCrash(ctx, "Check page load");

    const movieSelect = page.locator("select").first();
    if (await movieSelect.isVisible().catch(() => false)) {
      await selectFirstRealOption(ctx, "select", "Spoiler movie select");
    }

    const textArea = page.locator("textarea").first();
    if (await textArea.isVisible().catch(() => false)) {
      await textArea.fill("In the end, the hero defeats the villain and saves the world. Major plot twist: the villain was the hero's father all along.");
      await page.waitForTimeout(500);
    }

    await clickAndCheck(ctx, "Check for Spoilers", { text: /Check for Spoilers|Scanning/i, waitMs: 8000 });
    await checkNotStuckLoading(ctx, 15000);
    await checkForCrash(ctx, "After checking spoilers");

    const reviewsTab = page.locator("button").filter({ hasText: /Review/i }).first();
    if (await reviewsTab.isVisible().catch(() => false)) {
      await reviewsTab.click();
      await page.waitForTimeout(2000);
      await checkForCrash(ctx, "After switching to Reviews tab");

      const movieBtn = page.locator("button").filter({ hasText: /./i }).nth(3);
      if (await movieBtn.isVisible().catch(() => false)) {
        await movieBtn.click().catch(() => {});
        await page.waitForTimeout(3000);
        await checkForCrash(ctx, "After selecting movie for review");
      }
    }

    reportConsoleErrors(ctx);
    reportNetworkFailures(ctx);
  });

  // ─────────────────── AI: SCENE VIBES ───────────────────
  test("AI Scene Vibes — select movie, adjust timeline, click emotions", async ({ page }) => {
    const { ctx, ok } = await setup(page, "/b2c/ai/scene-vibes", "AI Scene Vibes");
    if (!ok) return;
    await checkForCrash(ctx, "Check page load");

    const movieSelect = page.locator("select").first();
    if (await movieSelect.isVisible().catch(() => false)) {
      await selectFirstRealOption(ctx, "select", "Scene Vibes movie select");
      await page.waitForTimeout(2000);
      await checkForCrash(ctx, "After selecting movie for Scene Vibes");
    }

    const emotions = ["Happy", "Sad", "Tense", "Excited", "Bored", "Scared"];
    for (const emotion of emotions) {
      const btn = page.locator("button").filter({ hasText: emotion }).first();
      if (await btn.isVisible().catch(() => false)) {
        await btn.click();
        await page.waitForTimeout(1000);
        await checkForCrash(ctx, `After clicking emotion "${emotion}"`);
      }
    }

    const rangeInput = page.locator("input[type='range']").first();
    if (await rangeInput.isVisible().catch(() => false)) {
      await rangeInput.fill("30");
      await page.waitForTimeout(1000);
      await checkForCrash(ctx, "After adjusting timeline slider");
    }

    reportConsoleErrors(ctx);
    reportNetworkFailures(ctx);
  });
});
