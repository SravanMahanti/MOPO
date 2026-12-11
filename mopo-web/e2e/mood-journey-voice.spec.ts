import { test, expect, type Page } from "@playwright/test";

/**
 * Mood Journey voice input (Phase 1, Web Speech API).
 *
 * SpeechRecognition is mocked via addInitScript: the mock records every
 * instance (lang / continuous / interimResults) and lets each test drive
 * interim/final results, errors, and browser-initiated ends. Backend is
 * mocked at the route level, same as mobile-signin-entry.spec.ts.
 * Real-device microphone behaviour is NOT covered here.
 */

const EMPTY_PAGE = {
  success: true,
  data: { items: [], page: 0, size: 18, totalItems: 0, totalPages: 1, hasNext: false, hasPrevious: false },
  timestamp: "2026-12-11T00:00:00Z",
};
const EMPTY_LIST = { success: true, data: [], timestamp: "2026-12-11T00:00:00Z" };

async function mockBackend(page: Page, onGenerate?: (body: { mood?: string }) => void) {
  await page.route("**/api/v1/auth/me", (route) =>
    route.fulfill({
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
        timestamp: "2026-12-11T00:00:00Z",
      }),
    }),
  );
  await page.route("**/api/v1/notifications/count", (route) =>
    route.fulfill({
      status: 200,
      contentType: "application/json",
      body: JSON.stringify({ success: true, data: { unreadCount: 0 }, timestamp: "2026-12-11T00:00:00Z" }),
    }),
  );
  await page.route("**/api/v1/movies*", (route) =>
    route.fulfill({ status: 200, contentType: "application/json", body: JSON.stringify(EMPTY_PAGE) }),
  );
  for (const path of ["promotions/public", "campaigns", "live-events", "ott-releases"]) {
    await page.route(`**/api/v1/${path}*`, (route) =>
      route.fulfill({ status: 200, contentType: "application/json", body: JSON.stringify(EMPTY_LIST) }),
    );
  }
  await page.route("**/api/v1/b2c/ai/mood-journey/history", (route) =>
    route.fulfill({ status: 200, contentType: "application/json", body: JSON.stringify(EMPTY_LIST) }),
  );
  await page.route("**/api/v1/b2c/ai/mood-journey", async (route) => {
    if (route.request().method() !== "POST") return route.fallback();
    const body = route.request().postDataJSON() as { mood?: string };
    onGenerate?.(body);
    await route.fulfill({
      status: 200,
      contentType: "application/json",
      body: JSON.stringify({
        success: true,
        data: {
          journeyId: 1,
          mood: body.mood ?? "",
          films: [
            {
              movieId: 1,
              title: "Mock Uplift Film",
              year: 2024,
              genre: "Drama",
              reason: "A gentle pick for a heavy day.",
              emotionalRole: "Uplift",
            },
          ],
        },
        timestamp: "2026-12-11T00:00:00Z",
      }),
    });
  });
}

/** Install a controllable SpeechRecognition mock (webkit-prefixed, like Safari). */
async function mockSpeechRecognition(page: Page) {
  await page.addInitScript(() => {
    type Handler = ((event: never) => void) | null;
    class MockSpeechRecognition {
      lang = "";
      continuous = false;
      interimResults = false;
      maxAlternatives = 1;
      started = false;
      onresult: Handler = null;
      onerror: Handler = null;
      onend: (() => void) | null = null;
      onstart: (() => void) | null = null;
      constructor() {
        (window as unknown as { __voiceMock: { instances: MockSpeechRecognition[] } }).__voiceMock.instances.push(this);
      }
      start() {
        this.started = true;
        this.onstart?.();
      }
      stop() {
        this.onend?.();
      }
      abort() {
        this.onend?.();
      }
    }
    const w = window as unknown as Record<string, unknown>;
    w.__voiceMock = { instances: [] as MockSpeechRecognition[] };
    // Only the prefixed constructor, to prove the webkit path is handled.
    Object.defineProperty(window, "SpeechRecognition", { value: undefined, configurable: true });
    Object.defineProperty(window, "webkitSpeechRecognition", {
      value: MockSpeechRecognition,
      configurable: true,
    });

    const last = () =>
      (w.__voiceMock as { instances: MockSpeechRecognition[] }).instances.at(-1) as MockSpeechRecognition;
    const makeResult = (transcript: string, isFinal: boolean) => {
      const result = [{ transcript, confidence: 0.95 }] as unknown as Record<string, unknown>;
      result.isFinal = isFinal;
      return result;
    };
    w.__emitVoice = (finalText: string, interimText = "") => {
      const results: unknown[] = [];
      if (finalText) results.push(makeResult(finalText, true));
      if (interimText) results.push(makeResult(interimText, false));
      (last().onresult as (e: unknown) => void)?.({ resultIndex: 0, results });
    };
    w.__emitVoiceError = (error: string) => {
      (last().onerror as (e: unknown) => void)?.({ error });
    };
    w.__endVoice = () => last().onend?.();
    w.__voiceInstances = () =>
      (w.__voiceMock as { instances: MockSpeechRecognition[] }).instances.map((i) => ({
        lang: i.lang,
        continuous: i.continuous,
        interimResults: i.interimResults,
        started: i.started,
      }));
  });
}

async function mockUnsupported(page: Page) {
  await page.addInitScript(() => {
    Object.defineProperty(window, "SpeechRecognition", { value: undefined, configurable: true });
    Object.defineProperty(window, "webkitSpeechRecognition", { value: undefined, configurable: true });
  });
}

async function expectNoHorizontalOverflow(page: Page) {
  const overflow = await page.evaluate(
    () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
  );
  expect(overflow).toBeLessThanOrEqual(1);
}

test.describe("Mood Journey voice input — phone viewport (390px)", () => {
  test.use({ viewport: { width: 390, height: 844 }, hasTouch: true });

  test("dictation streams interim+final into the box, stays editable, and submits the edited text", async ({
    page,
  }) => {
    let submittedMood: string | undefined;
    await mockSpeechRecognition(page);
    await mockBackend(page, (body) => {
      submittedMood = body.mood;
    });
    await page.goto("/b2c/ai/mood-journey");

    const textarea = page.locator("#mood-input");
    const language = page.getByLabel("Voice input language");
    const mic = page.getByRole("button", { name: "Start voice input" });

    // All required languages are offered; Telugu is the default.
    await expect(language).toHaveValue("te-IN");
    const codes = await language.locator("option").evaluateAll((opts) =>
      opts.map((o) => (o as HTMLOptionElement).value),
    );
    expect(codes).toEqual(["te-IN", "en-IN", "hi-IN", "ta-IN", "kn-IN", "ml-IN"]);

    // Privacy copy is visible before the mic is ever tapped.
    await expect(page.getByText(/MOPO stores no audio/)).toBeVisible();

    // Existing typed text is preserved and dictation appends to it.
    await textarea.fill("Already typed.");
    await language.selectOption("hi-IN");
    await mic.click();
    await expect(page.getByText(/Listening… speak now/)).toBeVisible();
    await expect(page.getByRole("button", { name: "Stop voice input" })).toHaveAttribute(
      "aria-pressed",
      "true",
    );
    const instances = await page.evaluate(
      () => (window as unknown as { __voiceInstances: () => unknown[] }).__voiceInstances(),
    );
    expect(instances).toEqual([
      { lang: "hi-IN", continuous: true, interimResults: true, started: true },
    ]);

    // Interim words appear live, then are replaced by the final transcript.
    await page.evaluate(() =>
      (window as unknown as { __emitVoice: (f: string, i?: string) => void }).__emitVoice(
        "",
        "mera mood kharab",
      ),
    );
    await expect(textarea).toHaveValue("Already typed. mera mood kharab");
    await page.evaluate(() =>
      (window as unknown as { __emitVoice: (f: string, i?: string) => void }).__emitVoice(
        "mera mood kharab hai, breakup hua hai",
        "lekin happy",
      ),
    );
    await expect(textarea).toHaveValue(
      "Already typed. mera mood kharab hai, breakup hua hai lekin happy",
    );

    // Switching language mid-dictation restarts recognition, keeping text.
    await language.selectOption("en-IN");
    const afterSwitch = await page.evaluate(
      () => (window as unknown as { __voiceInstances: () => { lang: string }[] }).__voiceInstances(),
    );
    expect(afterSwitch.at(-1)?.lang).toBe("en-IN");
    await page.evaluate(() =>
      (window as unknown as { __emitVoice: (f: string, i?: string) => void }).__emitVoice(
        "I want a happy movie",
      ),
    );
    await expect(textarea).toHaveValue(/I want a happy movie$/);

    // Stop, edit by hand, submit — the edited text is what gets sent.
    await page.getByRole("button", { name: "Stop voice input" }).click();
    await expect(page.getByText(/Stopped\. Your words are in the box/)).toBeVisible();
    const dictated = await textarea.inputValue();
    await textarea.fill(`${dictated} (edited by hand)`);
    await page.getByRole("button", { name: /Generate My Film Journey/ }).click();
    await expect(page.getByText("Mock Uplift Film")).toBeVisible();
    expect(submittedMood).toBe(`${dictated} (edited by hand)`);

    await expectNoHorizontalOverflow(page);
  });

  test("browser auto-end restarts dictation without losing or duplicating words", async ({ page }) => {
    await mockSpeechRecognition(page);
    await mockBackend(page);
    await page.goto("/b2c/ai/mood-journey");

    const textarea = page.locator("#mood-input");
    await page.getByRole("button", { name: "Start voice input" }).click();
    await page.evaluate(() =>
      (window as unknown as { __emitVoice: (f: string) => void }).__emitVoice("naa mood baagaledu"),
    );
    await expect(textarea).toHaveValue("naa mood baagaledu");

    // Chrome ends recognition after a pause; the component restarts it.
    await page.evaluate(() => (window as unknown as { __endVoice: () => void }).__endVoice());
    await expect(page.getByText(/Listening… speak now/)).toBeVisible();
    await page.evaluate(() =>
      (window as unknown as { __emitVoice: (f: string) => void }).__emitVoice("happy cinema kaavaali"),
    );
    await expect(textarea).toHaveValue("naa mood baagaledu happy cinema kaavaali");

    await page.getByRole("button", { name: "Stop voice input" }).click();
    await expect(textarea).toHaveValue("naa mood baagaledu happy cinema kaavaali");
  });

  test("mic permission denied shows a clear error and typing still works", async ({ page }) => {
    await mockSpeechRecognition(page);
    await mockBackend(page);
    await page.goto("/b2c/ai/mood-journey");

    await page.getByRole("button", { name: "Start voice input" }).click();
    await page.evaluate(() =>
      (window as unknown as { __emitVoiceError: (e: string) => void }).__emitVoiceError("not-allowed"),
    );
    // Filter by text: Next's route announcer is also role="alert".
    await expect(
      page.getByRole("alert").filter({ hasText: "Microphone permission was denied" }),
    ).toBeVisible();
    // Mic is available again for a retry, and the text box never locked.
    await expect(page.getByRole("button", { name: "Start voice input" })).toBeEnabled();
    await page.locator("#mood-input").fill("typed after denial");
    await expect(page.locator("#mood-input")).toHaveValue("typed after denial");
    await expectNoHorizontalOverflow(page);
  });

  test("repeated silence gives up with a no-speech message instead of looping forever", async ({
    page,
  }) => {
    await mockSpeechRecognition(page);
    await mockBackend(page);
    await page.goto("/b2c/ai/mood-journey");

    await page.getByRole("button", { name: "Start voice input" }).click();
    for (let i = 0; i < 8; i++) {
      await page.evaluate(() => {
        const w = window as unknown as {
          __emitVoiceError: (e: string) => void;
          __endVoice: () => void;
        };
        w.__emitVoiceError("no-speech");
        w.__endVoice();
      });
    }
    await expect(page.getByText(/I didn't hear anything/)).toBeVisible();
    await expect(page.getByRole("button", { name: "Start voice input" })).toBeEnabled();
    const count = await page.evaluate(
      () => (window as unknown as { __voiceInstances: () => unknown[] }).__voiceInstances().length,
    );
    expect(count).toBeLessThanOrEqual(6);
  });

  test("unsupported browser disables the mic with an explanation; typing and submit still work", async ({
    page,
  }) => {
    let submittedMood: string | undefined;
    await mockUnsupported(page);
    await mockBackend(page, (body) => {
      submittedMood = body.mood;
    });
    await page.goto("/b2c/ai/mood-journey");

    await expect(page.getByText(/Voice input isn't supported in this browser/)).toBeVisible();
    await expect(page.getByRole("button", { name: "Start voice input" })).toBeDisabled();
    await expect(page.getByLabel("Voice input language")).toBeDisabled();

    await page.locator("#mood-input").fill("sad today, want something uplifting");
    await page.getByRole("button", { name: /Generate My Film Journey/ }).click();
    await expect(page.getByText("Mock Uplift Film")).toBeVisible();
    expect(submittedMood).toBe("sad today, want something uplifting");
    await expectNoHorizontalOverflow(page);
  });
});
