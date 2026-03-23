import { Page, expect } from "@playwright/test";
import { reportBug, type Severity, type Category } from "./bug-reporter";

const ERROR_OVERLAY_SELECTORS = [
  "nextjs-portal", // Next.js error overlay custom element
  "[data-nextjs-dialog]",
  "#__next-build-watcher",
];

const ERROR_TEXT_PATTERNS = [
  "Unhandled Runtime Error",
  "Application error",
  "Cannot read properties",
  "TypeError",
  "ReferenceError",
  "500 Internal Server Error",
  "is not a function",
  "is not defined",
  "is undefined",
];

const NOISE_PATTERNS = [
  "favicon",
  "manifest",
  "hydrat",
  "hot-update",
  "__nextjs",
  "webpack",
  "fast-refresh",
];

export interface PageContext {
  page: Page;
  route: string;
  label: string;
  consoleErrors: string[];
  networkFailures: string[];
  networkRequests: { method: string; url: string; status?: number }[];
  steps: string[];
}

export function createPageContext(page: Page, route: string, label: string): PageContext {
  const ctx: PageContext = {
    page,
    route,
    label,
    consoleErrors: [],
    networkFailures: [],
    networkRequests: [],
    steps: [],
  };

  page.on("console", (msg) => {
    if (msg.type() === "error") {
      const text = msg.text();
      if (!NOISE_PATTERNS.some((n) => text.includes(n))) {
        ctx.consoleErrors.push(text);
      }
    }
  });

  page.on("requestfailed", (req) => {
    const url = req.url();
    if (NOISE_PATTERNS.some((n) => url.includes(n))) return;
    ctx.networkFailures.push(
      `${req.method()} ${url} — ${req.failure()?.errorText || "unknown"}`
    );
  });

  page.on("response", (resp) => {
    ctx.networkRequests.push({
      method: resp.request().method(),
      url: resp.url(),
      status: resp.status(),
    });
  });

  return ctx;
}

export function fileBug(
  ctx: PageContext,
  severity: Severity,
  category: Category,
  title: string,
  description: string
) {
  reportBug({
    severity,
    category,
    page: ctx.route,
    title: `${ctx.label}: ${title}`,
    description,
    consoleErrors: ctx.consoleErrors.slice(0, 8),
    networkFailures: ctx.networkFailures.slice(0, 8),
    steps: [...ctx.steps],
  });
}

export async function screenshotOnError(ctx: PageContext, name: string) {
  try {
    const dir = "e2e/reports/screenshots";
    const safeName = name.replace(/[^a-zA-Z0-9_-]/g, "_");
    await ctx.page.screenshot({
      path: `${dir}/${safeName}-${Date.now()}.png`,
      fullPage: true,
    });
  } catch {
    // ignore screenshot failures
  }
}

/** Navigate to route, wait for network idle, return true if page loaded OK. */
export async function navigateAndWait(ctx: PageContext): Promise<boolean> {
  ctx.steps.push(`Navigate to ${ctx.route}`);
  try {
    const response = await ctx.page.goto(ctx.route, {
      waitUntil: "domcontentloaded",
      timeout: 20000,
    });

    if (response && response.status() >= 400) {
      fileBug(ctx, "CRITICAL", "NAVIGATION",
        `HTTP ${response.status()}`,
        `Page returned HTTP ${response.status()}.`
      );
      return false;
    }

    await ctx.page.waitForLoadState("networkidle", { timeout: 15000 }).catch(() => {});
    await ctx.page.waitForTimeout(1500);
    return true;
  } catch (err: unknown) {
    const message = err instanceof Error ? err.message : String(err);
    fileBug(ctx, "CRITICAL", "NAVIGATION",
      "Page failed to load",
      `Navigation error: ${message}`
    );
    return false;
  }
}

/** Check for Next.js error overlay and error text patterns in body. */
export async function checkForCrash(ctx: PageContext, stepDesc?: string): Promise<boolean> {
  if (stepDesc) ctx.steps.push(stepDesc);

  for (const selector of ERROR_OVERLAY_SELECTORS) {
    const overlay = await ctx.page.locator(selector).first().isVisible().catch(() => false);
    if (overlay) {
      await screenshotOnError(ctx, `crash-${ctx.label}`);
      fileBug(ctx, "CRITICAL", "UI",
        "Next.js Error Overlay appeared",
        `The Next.js error overlay (${selector}) appeared after: ${stepDesc || "page load"}`
      );
      return true;
    }
  }

  const bodyText = await ctx.page.textContent("body").catch(() => "");
  for (const pattern of ERROR_TEXT_PATTERNS) {
    if (bodyText?.includes(pattern)) {
      await screenshotOnError(ctx, `error-text-${ctx.label}`);
      fileBug(ctx, "CRITICAL", "UI",
        `"${pattern}" visible on page`,
        `Error text "${pattern}" found after: ${stepDesc || "page load"}`
      );
      return true;
    }
  }

  return false;
}

/** Report any console errors accumulated since last check. */
export function reportConsoleErrors(ctx: PageContext) {
  if (ctx.consoleErrors.length > 0) {
    fileBug(ctx, "MEDIUM", "UI",
      `${ctx.consoleErrors.length} console error(s)`,
      `JavaScript console errors detected.`
    );
  }
}

/** Report any failed API requests. */
export function reportNetworkFailures(ctx: PageContext) {
  const apiFailures = ctx.networkFailures.filter((f) => f.includes("/api/"));
  if (apiFailures.length > 0) {
    fileBug(ctx, "HIGH", "API",
      `${apiFailures.length} API request(s) failed`,
      `API calls failed during interaction.`
    );
  }
}

/** Click a button by role/text, wait, then check for crash. Returns true if click succeeded without crash. */
export async function clickAndCheck(
  ctx: PageContext,
  locatorDesc: string,
  options?: {
    role?: "button" | "link";
    text?: string | RegExp;
    selector?: string;
    waitMs?: number;
  }
): Promise<boolean> {
  const { role = "button", text, selector, waitMs = 3000 } = options || {};

  ctx.steps.push(`Click "${locatorDesc}"`);

  try {
    let locator;
    if (selector) {
      locator = ctx.page.locator(selector).first();
    } else if (text) {
      locator = ctx.page.getByRole(role, { name: text }).first();
    } else {
      locator = ctx.page.getByRole(role, { name: locatorDesc }).first();
    }

    const isVisible = await locator.isVisible().catch(() => false);
    if (!isVisible) {
      ctx.steps.push(`"${locatorDesc}" not visible — skipping`);
      return true;
    }

    const isDisabled = await locator.isDisabled().catch(() => false);
    if (isDisabled) {
      ctx.steps.push(`"${locatorDesc}" is disabled — skipping`);
      return true;
    }

    await locator.click({ timeout: 5000 });
    await ctx.page.waitForTimeout(waitMs);

    const crashed = await checkForCrash(ctx, `After clicking "${locatorDesc}"`);
    return !crashed;
  } catch (err: unknown) {
    const msg = err instanceof Error ? err.message : String(err);
    if (msg.includes("not visible") || msg.includes("not found") || msg.includes("strict mode")) {
      ctx.steps.push(`"${locatorDesc}" — ${msg.slice(0, 100)}`);
      return true;
    }
    fileBug(ctx, "HIGH", "INTERACTION",
      `Click "${locatorDesc}" failed`,
      `Error clicking: ${msg.slice(0, 200)}`
    );
    return false;
  }
}

/** Fill a form field, then check for crash. */
export async function fillAndCheck(
  ctx: PageContext,
  locatorDesc: string,
  value: string,
  options?: {
    selector?: string;
    placeholder?: string;
    label?: string;
  }
): Promise<boolean> {
  ctx.steps.push(`Fill "${locatorDesc}" with "${value}"`);

  try {
    let locator;
    if (options?.selector) {
      locator = ctx.page.locator(options.selector).first();
    } else if (options?.placeholder) {
      locator = ctx.page.getByPlaceholder(options.placeholder).first();
    } else if (options?.label) {
      locator = ctx.page.getByLabel(options.label).first();
    } else {
      locator = ctx.page.getByPlaceholder(locatorDesc).first();
    }

    const isVisible = await locator.isVisible().catch(() => false);
    if (!isVisible) {
      ctx.steps.push(`"${locatorDesc}" field not visible — skipping`);
      return true;
    }

    await locator.fill(value, { timeout: 5000 });
    await ctx.page.waitForTimeout(500);
    return !(await checkForCrash(ctx, `After filling "${locatorDesc}"`));
  } catch (err: unknown) {
    const msg = err instanceof Error ? err.message : String(err);
    ctx.steps.push(`Fill "${locatorDesc}" — ${msg.slice(0, 100)}`);
    return true;
  }
}

/** Select from a <select> dropdown. */
export async function selectAndCheck(
  ctx: PageContext,
  locatorDesc: string,
  optionIndex: number,
  options?: { selector?: string; label?: string }
): Promise<boolean> {
  ctx.steps.push(`Select option ${optionIndex} in "${locatorDesc}"`);

  try {
    let locator;
    if (options?.selector) {
      locator = ctx.page.locator(options.selector).first();
    } else if (options?.label) {
      locator = ctx.page.getByLabel(options.label).first();
    } else {
      locator = ctx.page.locator("select").first();
    }

    const isVisible = await locator.isVisible().catch(() => false);
    if (!isVisible) {
      ctx.steps.push(`"${locatorDesc}" select not visible — skipping`);
      return true;
    }

    const optionValues = await locator.locator("option").allTextContents();
    if (optionIndex >= optionValues.length) {
      ctx.steps.push(`"${locatorDesc}" only has ${optionValues.length} options`);
      return true;
    }

    await locator.selectOption({ index: optionIndex });
    await ctx.page.waitForTimeout(1000);
    return !(await checkForCrash(ctx, `After selecting in "${locatorDesc}"`));
  } catch (err: unknown) {
    const msg = err instanceof Error ? err.message : String(err);
    ctx.steps.push(`Select "${locatorDesc}" — ${msg.slice(0, 100)}`);
    return true;
  }
}

/** Select the first real option (skipping blank/placeholder) from a select. */
export async function selectFirstRealOption(
  ctx: PageContext,
  selectSelector: string,
  label: string
): Promise<boolean> {
  ctx.steps.push(`Select first real option in "${label}"`);
  try {
    const sel = ctx.page.locator(selectSelector).first();
    const isVisible = await sel.isVisible().catch(() => false);
    if (!isVisible) {
      ctx.steps.push(`"${label}" select not visible — skipping`);
      return true;
    }
    const options = await sel.locator("option").all();
    for (let i = 0; i < options.length; i++) {
      const val = await options[i].getAttribute("value");
      const text = await options[i].textContent();
      if (val && val !== "" && !text?.toLowerCase().includes("select")) {
        await sel.selectOption({ index: i });
        await ctx.page.waitForTimeout(1500);
        return !(await checkForCrash(ctx, `After selecting "${text}" in "${label}"`));
      }
    }
    ctx.steps.push(`No real options found in "${label}"`);
    return true;
  } catch (err: unknown) {
    const msg = err instanceof Error ? err.message : String(err);
    ctx.steps.push(`selectFirstRealOption "${label}" — ${msg.slice(0, 100)}`);
    return true;
  }
}

/** Check that after an action, the page is not stuck on a loading spinner for too long. */
export async function checkNotStuckLoading(ctx: PageContext, waitMs = 12000): Promise<boolean> {
  ctx.steps.push(`Wait up to ${waitMs}ms for loading to finish`);
  const start = Date.now();
  while (Date.now() - start < waitMs) {
    const bodyText = await ctx.page.textContent("body").catch(() => "");
    const hasSpinner =
      bodyText?.includes("Loading") ||
      bodyText?.includes("Generating") ||
      bodyText?.includes("Analyzing") ||
      bodyText?.includes("Scanning");
    if (!hasSpinner) return true;
    await ctx.page.waitForTimeout(1000);
  }
  fileBug(ctx, "MEDIUM", "PERFORMANCE",
    `Page stuck loading for ${waitMs}ms`,
    `Loading indicator still visible after ${waitMs}ms.`
  );
  return false;
}

/** Collect all visible buttons on the page. */
export async function getAllVisibleButtons(ctx: PageContext): Promise<string[]> {
  try {
    const buttons = await ctx.page.getByRole("button").all();
    const labels: string[] = [];
    for (const btn of buttons) {
      const visible = await btn.isVisible().catch(() => false);
      if (!visible) continue;
      const text = (await btn.textContent().catch(() => ""))?.trim();
      if (text) labels.push(text);
    }
    return labels;
  } catch {
    return [];
  }
}
