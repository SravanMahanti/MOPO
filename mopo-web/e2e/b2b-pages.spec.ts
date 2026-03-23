import { test, expect } from "@playwright/test";
import { loginAsB2B, getAuthTokens } from "./helpers/auth";
import { reportBug } from "./helpers/bug-reporter";
import {
  createPageContext,
  navigateAndWait,
  checkForCrash,
  clickAndCheck,
  fillAndCheck,
  selectFirstRealOption,
  reportConsoleErrors,
  reportNetworkFailures,
  checkNotStuckLoading,
} from "./helpers/page-tester";

test.describe("B2B Deep Interaction Tests", () => {
  let b2bToken = "";

  test.beforeAll(async () => {
    try {
      const tokens = await getAuthTokens();
      b2bToken = tokens.b2bToken;
    } catch {
      reportBug({
        severity: "CRITICAL",
        category: "AUTH",
        page: "/api/v1/auth/login",
        title: "Cannot authenticate B2B user — backend may be down",
        description: "Failed to get auth tokens. Is the backend running on port 8081?",
      });
    }
  });

  async function setup(page: Parameters<Parameters<typeof test>[1]>[0]["page"], route: string, label: string) {
    if (b2bToken) await loginAsB2B(page, b2bToken);
    const ctx = createPageContext(page, route, label);
    const ok = await navigateAndWait(ctx);
    return { ctx, ok };
  }

  // ─────────────────── DASHBOARD ───────────────────
  test("Dashboard — load, click tool cards, navigate", async ({ page }) => {
    const { ctx, ok } = await setup(page, "/b2b/dashboard", "Dashboard");
    if (!ok) return;
    await checkForCrash(ctx, "Check page load");

    const toolLinks = [
      "a[href*='/b2b/ai/']",
      "a[href*='/b2b/supercuts']",
      "a[href*='/b2b/analytics']",
      "a[href*='/b2b/campaigns']",
    ];
    for (const selector of toolLinks) {
      const link = page.locator(selector).first();
      if (await link.isVisible().catch(() => false)) {
        ctx.steps.push(`Found link: ${selector}`);
      }
    }

    await clickAndCheck(ctx, "Analytics", { text: /Analytics/i, role: "link" });
    await page.goBack().catch(() => {});
    await page.waitForTimeout(1000);

    reportConsoleErrors(ctx);
    reportNetworkFailures(ctx);
  });

  // ─────────────────── AI: BOX OFFICE ───────────────────
  test("AI Box Office — search movie, select markets, generate prediction", async ({ page }) => {
    const { ctx, ok } = await setup(page, "/b2b/ai/box-office", "AI Box Office");
    if (!ok) return;
    await checkForCrash(ctx, "Check page load");

    await fillAndCheck(ctx, "Movie search", "Pushpa", {
      placeholder: "Search for a movie...",
    });
    await page.waitForTimeout(3000);
    await checkForCrash(ctx, "After searching movie");

    const searchResult = page.locator("button").filter({ hasText: /Pushpa|Movie/i }).first();
    if (await searchResult.isVisible().catch(() => false)) {
      await searchResult.click();
      await page.waitForTimeout(1500);
      await checkForCrash(ctx, "After selecting movie from search");
    }

    const marketCheckboxes = page.locator("input[type='checkbox']");
    const checkboxCount = await marketCheckboxes.count();
    for (let i = 0; i < Math.min(checkboxCount, 3); i++) {
      const cb = marketCheckboxes.nth(i);
      if (await cb.isVisible().catch(() => false)) {
        await cb.check().catch(() => {});
        await page.waitForTimeout(300);
      }
    }

    const budgetSlider = page.locator("input[type='range']").first();
    if (await budgetSlider.isVisible().catch(() => false)) {
      await budgetSlider.fill("50");
      await page.waitForTimeout(500);
    }

    await clickAndCheck(ctx, "Generate Prediction", { text: /Generate Prediction/i, waitMs: 8000 });
    await checkNotStuckLoading(ctx, 20000);
    await checkForCrash(ctx, "After generating prediction");

    reportConsoleErrors(ctx);
    reportNetworkFailures(ctx);
  });

  // ─────────────────── AI: AUDIENCE DNA ───────────────────
  test("AI Audience DNA — select movie, profile audience", async ({ page }) => {
    const { ctx, ok } = await setup(page, "/b2b/ai/audience-dna", "AI Audience DNA");
    if (!ok) return;
    await checkForCrash(ctx, "Check page load");

    await selectFirstRealOption(ctx, "select", "Audience DNA movie select");
    await page.waitForTimeout(1500);
    await checkForCrash(ctx, "After selecting movie");

    await clickAndCheck(ctx, "Profile Audience DNA", {
      text: /Profile Audience DNA|Analyzing/i,
      waitMs: 10000,
    });
    await checkNotStuckLoading(ctx, 20000);
    await checkForCrash(ctx, "After profiling audience DNA");

    const bodyText = await page.textContent("body").catch(() => "");
    if (bodyText?.includes("Psychographic") || bodyText?.includes("Demographic")) {
      ctx.steps.push("Results rendered — Psychographic/Demographic sections visible");
    }

    reportConsoleErrors(ctx);
    reportNetworkFailures(ctx);
  });

  // ─────────────────── AI: MARKETING BRIEF ───────────────────
  test("AI Marketing Brief — select movie, set budget, generate brief", async ({ page }) => {
    const { ctx, ok } = await setup(page, "/b2b/ai/marketing-brief", "AI Marketing Brief");
    if (!ok) return;
    await checkForCrash(ctx, "Check page load");

    await selectFirstRealOption(ctx, "select", "Marketing Brief movie select");
    await page.waitForTimeout(1500);
    await checkForCrash(ctx, "After selecting movie");

    const budgetInput = page.locator("input[type='number']").first();
    if (await budgetInput.isVisible().catch(() => false)) {
      await budgetInput.fill("10000000");
      await page.waitForTimeout(500);
      await checkForCrash(ctx, "After setting budget to 10M");
    }

    const audienceTextarea = page.locator("textarea").first();
    if (await audienceTextarea.isVisible().catch(() => false)) {
      await audienceTextarea.fill("Film enthusiasts ages 18-45, interested in action and drama");
      await page.waitForTimeout(500);
    }

    await clickAndCheck(ctx, "Generate Brief", {
      text: /Generate Brief|Generating/i,
      waitMs: 15000,
    });
    await checkNotStuckLoading(ctx, 25000);
    await checkForCrash(ctx, "After generating marketing brief");

    const bodyText = await page.textContent("body").catch(() => "");
    if (bodyText?.includes("Budget must be greater than 0")) {
      reportBug({
        severity: "CRITICAL",
        category: "VALIDATION",
        page: "/b2b/ai/marketing-brief",
        title: "Marketing Brief: Budget validation fails despite valid input",
        description: "Budget field shows 10000000 but server rejects with 'Budget must be greater than 0'. Frontend-backend field name mismatch.",
        steps: ctx.steps,
      });
    }

    if (bodyText?.includes("Generation Error") && !bodyText?.includes("Budget must")) {
      reportBug({
        severity: "HIGH",
        category: "API",
        page: "/b2b/ai/marketing-brief",
        title: "Marketing Brief: Generation failed",
        description: "The brief generation returned an error.",
        steps: ctx.steps,
      });
    }

    if (bodyText?.includes("Marketing Brief:") || bodyText?.includes("Executive")) {
      ctx.steps.push("Brief results rendered successfully");

      await clickAndCheck(ctx, "Download", { text: /Download/i, waitMs: 2000 });
      await checkForCrash(ctx, "After clicking Download");
    }

    reportConsoleErrors(ctx);
    reportNetworkFailures(ctx);
  });

  // ─────────────────── AI: HEALTH SCORE ───────────────────
  test("AI Health Score — search film, analyze", async ({ page }) => {
    const { ctx, ok } = await setup(page, "/b2b/ai/health-score", "AI Health Score");
    if (!ok) return;
    await checkForCrash(ctx, "Check page load");

    await fillAndCheck(ctx, "Search films", "a", { placeholder: "Search films" });
    await page.waitForTimeout(2000);
    await checkForCrash(ctx, "After searching films");

    const filmBtn = page.locator("button").filter({ hasText: /./i }).first();
    if (await filmBtn.isVisible().catch(() => false)) {
      await filmBtn.click();
      await page.waitForTimeout(8000);
      await checkNotStuckLoading(ctx, 15000);
      await checkForCrash(ctx, "After analyzing film health score");
    }

    reportConsoleErrors(ctx);
    reportNetworkFailures(ctx);
  });

  // ─────────────────── AI: RELEASE TIMING ───────────────────
  test("AI Release Timing — select movie, markets, analyze", async ({ page }) => {
    const { ctx, ok } = await setup(page, "/b2b/ai/release-timing", "AI Release Timing");
    if (!ok) return;
    await checkForCrash(ctx, "Check page load");

    await selectFirstRealOption(ctx, "select", "Release Timing movie select");
    await page.waitForTimeout(1500);

    const marketCheckboxes = page.locator("input[type='checkbox']");
    const cbCount = await marketCheckboxes.count();
    for (let i = 0; i < Math.min(cbCount, 2); i++) {
      const cb = marketCheckboxes.nth(i);
      if (await cb.isVisible().catch(() => false)) {
        await cb.check().catch(() => {});
      }
    }

    const numberInputs = page.locator("input[type='number']");
    const numCount = await numberInputs.count();
    if (numCount >= 2) {
      await numberInputs.nth(0).fill("5").catch(() => {});
      await numberInputs.nth(1).fill("50").catch(() => {});
    }

    await clickAndCheck(ctx, "Analyze Release Timing", {
      text: /Analyze Release Timing|Analyzing/i,
      waitMs: 10000,
    });
    await checkNotStuckLoading(ctx, 20000);
    await checkForCrash(ctx, "After analyzing release timing");

    reportConsoleErrors(ctx);
    reportNetworkFailures(ctx);
  });

  // ─────────────────── AI: PIRACY SHIELD ───────────────────
  test("AI Piracy Shield — select movie, set date, select channels, run", async ({ page }) => {
    const { ctx, ok } = await setup(page, "/b2b/ai/piracy-shield", "AI Piracy Shield");
    if (!ok) return;
    await checkForCrash(ctx, "Check page load");

    await selectFirstRealOption(ctx, "select", "Piracy Shield movie select");

    const dateInput = page.locator("input[type='date']").first();
    if (await dateInput.isVisible().catch(() => false)) {
      await dateInput.fill("2025-12-01");
      await page.waitForTimeout(500);
    }

    const channelCheckboxes = page.locator("input[type='checkbox']");
    const chCount = await channelCheckboxes.count();
    for (let i = 0; i < Math.min(chCount, 3); i++) {
      await channelCheckboxes.nth(i).check().catch(() => {});
    }

    await clickAndCheck(ctx, "Run Assessment", {
      text: /Run Assessment|Assessing/i,
      waitMs: 10000,
    });
    await checkNotStuckLoading(ctx, 20000);
    await checkForCrash(ctx, "After running piracy assessment");

    reportConsoleErrors(ctx);
    reportNetworkFailures(ctx);
  });

  // ─────────────────── AI: RIGHTS CLEARANCE ───────────────────
  test("AI Rights Clearance — search film, select territories/rights, analyze", async ({ page }) => {
    const { ctx, ok } = await setup(page, "/b2b/ai/rights-clearance", "AI Rights Clearance");
    if (!ok) return;
    await checkForCrash(ctx, "Check page load");

    await fillAndCheck(ctx, "Search film", "a", {
      placeholder: "Search for a movie",
    });
    await page.waitForTimeout(2000);

    const filmResult = page.locator("button").filter({ hasText: /./i }).first();
    if (await filmResult.isVisible().catch(() => false)) {
      await filmResult.click();
      await page.waitForTimeout(1500);
      await checkForCrash(ctx, "After selecting film");
    }

    const toggleButtons = await page.locator("button").all();
    let toggled = 0;
    for (const btn of toggleButtons) {
      const text = await btn.textContent().catch(() => "");
      if (
        text &&
        (text.includes("US") ||
          text.includes("UK") ||
          text.includes("India") ||
          text.includes("Theatrical") ||
          text.includes("Streaming") ||
          text.includes("Television"))
      ) {
        await btn.click().catch(() => {});
        toggled++;
        if (toggled >= 4) break;
      }
    }

    await clickAndCheck(ctx, "Analyze Rights Clearance", {
      text: /Analyze Rights|Analyzing/i,
      waitMs: 10000,
    });
    await checkNotStuckLoading(ctx, 20000);
    await checkForCrash(ctx, "After analyzing rights clearance");

    reportConsoleErrors(ctx);
    reportNetworkFailures(ctx);
  });

  // ─────────────────── CAMPAIGNS ───────────────────
  test("B2B Campaigns — load, view details, activate/end", async ({ page }) => {
    const { ctx, ok } = await setup(page, "/b2b/campaigns", "B2B Campaigns");
    if (!ok) return;
    await checkForCrash(ctx, "Check page load");

    const bodyText = await page.textContent("body").catch(() => "");
    if (bodyText?.includes("campaigns.map is not a function") || bodyText?.includes("TypeError")) {
      reportBug({
        severity: "CRITICAL",
        category: "UI",
        page: "/b2b/campaigns",
        title: "Campaigns page crashes — campaigns.map is not a function",
        description: "The campaigns list data shape is incorrect. API returns an object, frontend expects an array.",
        steps: ctx.steps,
      });
      return;
    }

    const viewDetailsLink = page.locator("a[href*='/b2b/campaigns/']").first();
    if (await viewDetailsLink.isVisible().catch(() => false)) {
      await viewDetailsLink.click();
      await page.waitForTimeout(3000);
      await checkForCrash(ctx, "After clicking View Details");

      await clickAndCheck(ctx, "Activate", { text: /Activate/i, waitMs: 5000 });
      await checkForCrash(ctx, "After clicking Activate");

      await clickAndCheck(ctx, "End Campaign", { text: /End Campaign/i, waitMs: 5000 });
      await checkForCrash(ctx, "After clicking End Campaign");
    }

    reportConsoleErrors(ctx);
    reportNetworkFailures(ctx);
  });

  // ─────────────────── PROMOTIONS ───────────────────
  test("Promotions — create, edit, delete", async ({ page }) => {
    const { ctx, ok } = await setup(page, "/b2b/promotions", "Promotions");
    if (!ok) return;
    await checkForCrash(ctx, "Check page load");

    await clickAndCheck(ctx, "Create Promotion", { text: /Create Promotion/i });
    await checkForCrash(ctx, "After clicking Create Promotion");

    const titleInput = page.locator("input").filter({ has: page.locator("[placeholder]") }).first();
    const allInputs = await page.locator("input[type='text'], input:not([type])").all();
    if (allInputs.length > 0) {
      await allInputs[0].fill("Playwright Test Promotion").catch(() => {});
    }

    const textarea = page.locator("textarea").first();
    if (await textarea.isVisible().catch(() => false)) {
      await textarea.fill("Test promotion description from automated tests");
    }

    const createSubmit = page.getByRole("button", { name: /^Create$|^Update$/i }).first();
    if (await createSubmit.isVisible().catch(() => false)) {
      await createSubmit.click({ force: true });
      await page.waitForTimeout(4000);
      await checkForCrash(ctx, "After submitting promotion form");
    }

    // Close modal if still open (press Escape or click backdrop)
    await page.keyboard.press("Escape").catch(() => {});
    await page.waitForTimeout(1000);

    const editBtn = page.getByRole("button", { name: /Edit/i }).first();
    if (await editBtn.isVisible().catch(() => false)) {
      const isObstructed = await editBtn.click({ timeout: 5000 }).then(() => false).catch(() => true);
      if (!isObstructed) {
        await page.waitForTimeout(2000);
        await checkForCrash(ctx, "After clicking Edit promotion");
      }
    }

    reportConsoleErrors(ctx);
    reportNetworkFailures(ctx);
  });

  // ─────────────────── STUDIO BRIDGE ───────────────────
  test("Studio Bridge — create post, pin, delete", async ({ page }) => {
    const { ctx, ok } = await setup(page, "/b2b/studio-bridge", "Studio Bridge");
    if (!ok) return;
    await checkForCrash(ctx, "Check page load");

    await clickAndCheck(ctx, "New Post", { text: /New Post/i });
    await checkForCrash(ctx, "After clicking New Post");

    await selectFirstRealOption(ctx, "select", "Film select for post");

    const allInputs = await page.locator("input[type='text'], input:not([type])").all();
    for (const input of allInputs) {
      const placeholder = await input.getAttribute("placeholder").catch(() => "");
      if (placeholder?.toLowerCase().includes("title") || allInputs.indexOf(input) === 0) {
        await input.fill("Test Studio Bridge Post").catch(() => {});
        break;
      }
    }

    const textarea = page.locator("textarea").first();
    if (await textarea.isVisible().catch(() => false)) {
      await textarea.fill("This is an automated test post from Playwright.");
    }

    await clickAndCheck(ctx, "Publish", { text: /Publish/i, waitMs: 5000 });
    await checkForCrash(ctx, "After publishing post");

    reportConsoleErrors(ctx);
    reportNetworkFailures(ctx);
  });

  // ─────────────────── SUPERCUTS ───────────────────
  test("Supercuts — load, navigate to create", async ({ page }) => {
    const { ctx, ok } = await setup(page, "/b2b/supercuts", "Smart Clips");
    if (!ok) return;
    await checkForCrash(ctx, "Check page load");

    await clickAndCheck(ctx, "Create Smart Clip", {
      text: /Create Smart Clip/i,
      role: "link",
    });
    await page.waitForTimeout(3000);
    await checkForCrash(ctx, "After navigating to create page");

    const videoUrlInput = page.locator("input").first();
    if (await videoUrlInput.isVisible().catch(() => false)) {
      await videoUrlInput.fill("https://example.com/test-video.mp4");
      await page.waitForTimeout(500);
    }

    const allInputs = await page.locator("input").all();
    for (const input of allInputs) {
      const placeholder = await input.getAttribute("placeholder").catch(() => "");
      if (placeholder?.toLowerCase().includes("title")) {
        await input.fill("Test Smart Clip").catch(() => {});
        break;
      }
    }

    await clickAndCheck(ctx, "Analyze for Clips", {
      text: /Analyze for Clips/i,
      waitMs: 8000,
    });
    await checkForCrash(ctx, "After analyzing for clips");

    reportConsoleErrors(ctx);
    reportNetworkFailures(ctx);
  });

  // ─────────────────── VALUATION ───────────────────
  test("Valuation — fill form, calculate, grade deal", async ({ page }) => {
    const { ctx, ok } = await setup(page, "/b2b/valuation", "Valuation");
    if (!ok) return;
    await checkForCrash(ctx, "Check page load");

    const genreSelect = page.locator("select").first();
    if (await genreSelect.isVisible().catch(() => false)) {
      await selectFirstRealOption(ctx, "select", "Genre select");
    }

    const numberInputs = page.locator("input[type='number'], input[type='text']");
    const inputs = await numberInputs.all();
    const testValues = ["120", "2025", "tt1234567"];
    for (let i = 0; i < Math.min(inputs.length, testValues.length); i++) {
      const isVisible = await inputs[i].isVisible().catch(() => false);
      if (isVisible) {
        await inputs[i].fill(testValues[i]).catch(() => {});
      }
    }

    await clickAndCheck(ctx, "Calculate Valuation", {
      text: /Calculate Valuation/i,
      waitMs: 8000,
    });
    await checkNotStuckLoading(ctx, 15000);
    await checkForCrash(ctx, "After calculating valuation");

    const gradeInputs = await page.locator("input").all();
    const gradeValues = ["Netflix", "5000000", "Exclusive worldwide streaming rights for 5 years"];
    let gradeIdx = 0;
    for (const input of gradeInputs) {
      const isVisible = await input.isVisible().catch(() => false);
      const type = await input.getAttribute("type").catch(() => "");
      if (isVisible && type !== "range" && type !== "checkbox" && gradeIdx < gradeValues.length) {
        const currentVal = await input.inputValue().catch(() => "");
        if (!currentVal) {
          await input.fill(gradeValues[gradeIdx]).catch(() => {});
          gradeIdx++;
        }
      }
    }

    const dealTextarea = page.locator("textarea").first();
    if (await dealTextarea.isVisible().catch(() => false)) {
      await dealTextarea.fill("Exclusive worldwide streaming rights for 5 years");
    }

    await clickAndCheck(ctx, "Grade Deal", { text: /Grade Deal/i, waitMs: 8000 });
    await checkNotStuckLoading(ctx, 15000);
    await checkForCrash(ctx, "After grading deal");

    reportConsoleErrors(ctx);
    reportNetworkFailures(ctx);
  });

  // ─────────────────── ANALYTICS ───────────────────
  test("Analytics — navigate all sub-pages", async ({ page }, testInfo) => {
    testInfo.setTimeout(120_000);
    const { ctx, ok } = await setup(page, "/b2b/analytics", "Analytics");
    if (!ok) return;
    await checkForCrash(ctx, "Check analytics overview");

    const subPages = [
      { path: "/b2b/analytics/box-office", label: "Box Office Data" },
      { path: "/b2b/analytics/movie-talk", label: "Movie Talk" },
      { path: "/b2b/analytics/movies", label: "Movie Search" },
      { path: "/b2b/analytics/piracy", label: "Piracy Detection" },
    ];

    for (const sub of subPages) {
      const subCtx = createPageContext(page, sub.path, sub.label);
      const subOk = await navigateAndWait(subCtx);
      if (!subOk) continue;
      await checkForCrash(subCtx, `${sub.label} page load`);

      const movieSelect = page.locator("select").first();
      if (await movieSelect.isVisible().catch(() => false)) {
        await selectFirstRealOption(subCtx, "select", `${sub.label} movie select`);
        await page.waitForTimeout(3000);
        await checkForCrash(subCtx, `After selecting movie on ${sub.label}`);
      }

      if (sub.path.includes("movies")) {
        const searchInput = page.locator("input").first();
        if (await searchInput.isVisible().catch(() => false)) {
          await searchInput.fill("Pushpa");
          await clickAndCheck(subCtx, "Search", { text: /Search/i, waitMs: 5000 });
          await checkForCrash(subCtx, "After movie search");

          await clickAndCheck(subCtx, "Import", { text: /Import/i, waitMs: 5000 });
          await checkForCrash(subCtx, "After clicking Import");
        }
      }

      if (sub.path.includes("movie-talk")) {
        await clickAndCheck(subCtx, "Refresh", { text: /Refresh/i, waitMs: 5000 });
        await checkForCrash(subCtx, "After clicking Refresh");
      }

      if (sub.path.includes("piracy")) {
        await clickAndCheck(subCtx, "Scan Now", { text: /Scan Now/i, waitMs: 8000 });
        await checkForCrash(subCtx, "After clicking Scan Now");
      }

      reportConsoleErrors(subCtx);
      reportNetworkFailures(subCtx);
    }
  });

  // ─────────────────── PIRACY PROTECTION ───────────────────
  test("Piracy Protection — scan, takedowns, monitoring, authorize", async ({ page }, testInfo) => {
    testInfo.setTimeout(120_000);
    const { ctx, ok } = await setup(page, "/b2b/piracy-protection", "Piracy Protection");
    if (!ok) return;
    await checkForCrash(ctx, "Check piracy hub load");

    // Scan & Takedown
    const scanCtx = createPageContext(page, "/b2b/piracy-protection/scan", "Scan & Takedown");
    await navigateAndWait(scanCtx);
    await checkForCrash(scanCtx, "Scan page load");

    await selectFirstRealOption(scanCtx, "select", "Scan movie select");
    await clickAndCheck(scanCtx, "Scan Now", {
      text: /Scan Now|Scanning/i,
      waitMs: 10000,
    });
    await checkNotStuckLoading(scanCtx, 15000);
    await checkForCrash(scanCtx, "After scanning");
    reportConsoleErrors(scanCtx);
    reportNetworkFailures(scanCtx);

    // Takedowns
    const tdCtx = createPageContext(page, "/b2b/piracy-protection/takedowns", "Takedown History");
    await navigateAndWait(tdCtx);
    await checkForCrash(tdCtx, "Takedowns page load");

    const tabNames = ["All", "Pending", "Sent", "Removed", "Failed"];
    for (const tab of tabNames) {
      const tabBtn = page.locator("button").filter({ hasText: tab }).first();
      if (await tabBtn.isVisible().catch(() => false)) {
        await tabBtn.click();
        await page.waitForTimeout(1500);
        await checkForCrash(tdCtx, `After clicking "${tab}" tab`);
      }
    }

    const movieFilter = page.locator("input[type='text']").first();
    if (await movieFilter.isVisible().catch(() => false)) {
      await movieFilter.fill("test");
      await page.waitForTimeout(1000);
    }
    reportConsoleErrors(tdCtx);
    reportNetworkFailures(tdCtx);

    // Monitoring
    const monCtx = createPageContext(page, "/b2b/piracy-protection/monitoring", "Piracy Monitoring");
    await navigateAndWait(monCtx);
    await checkForCrash(monCtx, "Monitoring page load");

    const monSearch = page.locator("input[type='text'], input[type='search']").first();
    if (await monSearch.isVisible().catch(() => false)) {
      await monSearch.fill("test");
      await page.waitForTimeout(1000);
    }

    await clickAndCheck(monCtx, "Save Settings", {
      text: /Save Settings|Saving/i,
      waitMs: 5000,
    });
    await checkForCrash(monCtx, "After saving monitoring settings");
    reportConsoleErrors(monCtx);
    reportNetworkFailures(monCtx);

    // Authorize
    const authCtx = createPageContext(page, "/b2b/piracy-protection/authorize", "DMCA Authorization");
    await navigateAndWait(authCtx);
    await checkForCrash(authCtx, "Authorize page load");

    const legalNameInput = page.locator("input").filter({ has: page.locator("[type]") });
    const authInputs = await page.locator("input[type='text'], input:not([type]):not([role])").all();
    const authValues = ["John Doe", "john@mopomovies.com", "REG-2025-001"];
    for (let i = 0; i < Math.min(authInputs.length, authValues.length); i++) {
      if (await authInputs[i].isVisible().catch(() => false)) {
        await authInputs[i].fill(authValues[i]).catch(() => {});
      }
    }

    const agreeCb = page.locator("input[type='checkbox']").last();
    if (await agreeCb.isVisible().catch(() => false)) {
      await agreeCb.check().catch(() => {});
    }

    await clickAndCheck(authCtx, "Sign & Authorize", {
      text: /Sign.*Authorize|Signing/i,
      waitMs: 5000,
    });
    await checkForCrash(authCtx, "After signing authorization");
    reportConsoleErrors(authCtx);
    reportNetworkFailures(authCtx);
  });

  // ─────────────────── BILLING ───────────────────
  test("Billing — load, click plan buttons", async ({ page }) => {
    const { ctx, ok } = await setup(page, "/b2b/billing", "Billing");
    if (!ok) return;
    await checkForCrash(ctx, "Check page load");

    const upgradeBtn = page.getByRole("button", { name: /Upgrade|Switch|Contact/i }).first();
    if (await upgradeBtn.isVisible().catch(() => false)) {
      await upgradeBtn.click().catch(() => {});
      await page.waitForTimeout(2000);
      await checkForCrash(ctx, "After clicking plan action");
    }

    reportConsoleErrors(ctx);
    reportNetworkFailures(ctx);
  });
});
