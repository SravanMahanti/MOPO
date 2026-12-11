import { test, expect } from "@playwright/test";

/**
 * Mobile sign-in-entry bug (found Dec 7, 2026, live re-test).
 *
 * On a phone there was no visible fan "Sign in" anywhere:
 * - SiteNav (homepage): the header "Sign in" link is `hidden sm:flex`,
 *   so below 640px it never renders. The hamburger menu does contain a
 *   "Sign in" link, but only after auth hydration finishes; while the
 *   free backend is cold/asleep, `hydrated` stays false and the menu
 *   shows no sign-in entry at all.
 * - B2CNavbar (every /b2c/* page — Discover, Watchlist, Favorites,
 *   Community, AI, Notifications): there was NO sign-in entry at all.
 *   Desktop header renders nothing for an anonymous visitor, the mobile
 *   hamburger menu has no sign-in link, and the bottom tab bar has none.
 *   Fans live on these pages, so this is where the bug bites hardest.
 * - /login 404s (the only real login page is /auth/login).
 *
 * Fix: mirror the desktop header entry on mobile — a visible "Sign in"
 * link in the header on all widths (SiteNav + B2CNavbar), a "Sign in"
 * link in the B2CNavbar hamburger menu, and a /login redirect to
 * /auth/login. All entries stay gated on `hydrated && !user` (the N5
 * rule): never show "Sign in" while the session state is unknown.
 *
 * The backend is mocked at the route level so these tests prove the
 * frontend behaviour without a running backend. /api/v1/auth/me answers
 * 401, so rehydrateSession() finishes with hydrated=true and no user.
 */

const EMPTY_PAGE = {
  success: true,
  data: {
    items: [],
    page: 0,
    size: 18,
    totalItems: 0,
    totalPages: 1,
    hasNext: false,
    hasPrevious: false,
  },
  timestamp: "2026-12-10T00:00:00Z",
};

const EMPTY_LIST = {
  success: true,
  data: [],
  timestamp: "2026-12-10T00:00:00Z",
};

async function mockAnonymous(page: import("@playwright/test").Page) {
  await page.route("**/api/v1/auth/me", async (route) => {
    await route.fulfill({
      status: 401,
      contentType: "application/json",
      body: JSON.stringify({ success: false, error: "Unauthorized" }),
    });
  });
  await page.route("**/api/v1/notifications/count", async (route) => {
    await route.fulfill({
      status: 200,
      contentType: "application/json",
      body: JSON.stringify({
        success: true,
        data: { unreadCount: 0 },
        timestamp: "2026-12-10T00:00:00Z",
      }),
    });
  });
}

async function mockCatalogEmpty(page: import("@playwright/test").Page) {
  await page.route("**/api/v1/movies*", async (route) => {
    await route.fulfill({
      status: 200,
      contentType: "application/json",
      body: JSON.stringify(EMPTY_PAGE),
    });
  });
  for (const path of ["promotions/public", "campaigns", "live-events", "ott-releases"]) {
    await page.route(`**/api/v1/${path}*`, async (route) => {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify(EMPTY_LIST),
      });
    });
  }
}

test.describe("Mobile sign-in entry — phone viewport (390px)", () => {
  test.use({ viewport: { width: 390, height: 844 } });

  test("homepage header shows a visible 'Sign in' that goes to /auth/login", async ({ page }) => {
    await mockAnonymous(page);
    await mockCatalogEmpty(page);
    await page.goto("/");

    const signIn = page.locator("header").getByRole("link", { name: "Sign in", exact: true });
    await expect(signIn).toBeVisible();
    await signIn.click();
    await expect(page).toHaveURL(/\/auth\/login/);
    await expect(page.getByText("Application error")).toHaveCount(0);
  });

  test("homepage hamburger menu contains 'Sign in'", async ({ page }) => {
    await mockAnonymous(page);
    await mockCatalogEmpty(page);
    await page.goto("/");
    await page.getByRole("button", { name: "Open menu" }).click();

    const menuSignIn = page
      .locator('nav[aria-label="Mobile"]')
      .getByRole("link", { name: "Sign in", exact: true });
    await expect(menuSignIn).toBeVisible();
    await expect(page.getByText("Application error")).toHaveCount(0);
  });

  test("Discover header shows a visible 'Sign in' that goes to /auth/login", async ({ page }) => {
    await mockAnonymous(page);
    await mockCatalogEmpty(page);
    await page.goto("/b2c/discover");

    const signIn = page.locator("header").getByRole("link", { name: "Sign in", exact: true });
    await expect(signIn).toBeVisible();
    await signIn.click();
    await expect(page).toHaveURL(/\/auth\/login/);
    await expect(page.getByText("Application error")).toHaveCount(0);
  });

  test("Discover hamburger menu contains 'Sign in'", async ({ page }) => {
    await mockAnonymous(page);
    await mockCatalogEmpty(page);
    await page.goto("/b2c/discover");
    await page.getByRole("button", { name: "Open menu" }).click();

    const menuSignIn = page
      .locator('nav[aria-label="Mobile"]')
      .getByRole("link", { name: "Sign in", exact: true });
    await expect(menuSignIn).toBeVisible();
    await expect(page.getByText("Application error")).toHaveCount(0);
  });

  test("/login redirects to /auth/login", async ({ page }) => {
    await mockAnonymous(page);
    await page.goto("/login");
    await expect(page).toHaveURL(/\/auth\/login/);
  });

  test("headers do not overflow horizontally at 390px", async ({ page }) => {
    await mockAnonymous(page);
    await mockCatalogEmpty(page);
    for (const path of ["/", "/b2c/discover"]) {
      await page.goto(path);
      // The fix puts a "Sign in" link in the header on phones; if the
      // header is too wide the page scrolls sideways. scrollWidth must
      // not exceed the viewport.
      const overflow = await page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      );
      expect(overflow).toBeLessThanOrEqual(0);
    }
    await expect(page.getByText("Application error")).toHaveCount(0);
  });

  test("signed-in fan never sees 'Sign in' (N5: no flicker, no false entry)", async ({
    page,
  }) => {
    // Register the response waiter before navigation: the absence
    // assertions below are only meaningful once hydration has settled,
    // and toHaveCount(0) would otherwise pass vacuously beforehand.
    const meResponse = page.waitForResponse("**/api/v1/auth/me");
    await page.route("**/api/v1/auth/me", async (route) => {
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({
          success: true,
          data: {
            id: 99,
            name: "Test Fan",
            email: "testfan@example.com",
            role: "B2C_USER",
            totalPoints: 0,
            fanLevel: "Newcomer",
            emailVerified: true,
          },
          timestamp: "2026-12-10T00:00:00Z",
        }),
      });
    });
    await mockCatalogEmpty(page);

    await page.goto("/");
    await meResponse;
    // Positive proof hydration settled as signed-in: the account link
    // is in the DOM (CSS-hidden below sm, so a plain locator, not
    // getByRole, which only sees visible elements).
    await expect(page.locator("header a[href='/b2c/profile']")).toHaveCount(1);
    await expect(
      page.locator("header").getByRole("link", { name: "Sign in", exact: true }),
    ).toHaveCount(0);

    // Same store carries over to Discover on client-side navigation.
    await page.goto("/b2c/discover");
    await expect(
      page.locator("header").getByRole("link", { name: "Sign in", exact: true }),
    ).toHaveCount(0);
    await expect(page.getByText("Application error")).toHaveCount(0);
  });
});

test.describe("Mobile sign-in entry — desktop parity", () => {
  test("Discover header shows 'Sign in' on desktop too", async ({ page }) => {
    await mockAnonymous(page);
    await mockCatalogEmpty(page);
    await page.goto("/b2c/discover");

    const signIn = page.locator("header").getByRole("link", { name: "Sign in", exact: true });
    await expect(signIn).toBeVisible();
    await expect(page.getByText("Application error")).toHaveCount(0);
  });
});
