"use client";

/**
 * Admin Wikidata context-catalog import (/admin/import).
 *
 * Minimal operator page (Dec 11, 2026): the import endpoint existed but
 * there was no UI to run it. ADMIN only — the backend enforces the role on
 * POST /api/v1/admin/wikidata-import regardless of what this page shows.
 *
 * Flow: "Run dry-run" fetches the committed payload and POSTs it in
 * chunks with dryRun=true, showing the aggregated JSON report. "Run
 * import (write)" stays disabled until a dry-run reports
 * createdContextOnly in [400, 1500] (the sanity gate agreed before the
 * first run), then POSTs dryRun=false chunk by chunk and shows the
 * aggregated report plus final catalog counts.
 *
 * Chunking (Dec 12, 2026): a single write of all 7,311 films exceeded
 * the Vercel proxy timeout (~2 min, HTTP 502, nothing committed — the
 * backend runs one transaction per request). 500-film write chunks
 * still 502'd after ~60s: the write path does many per-film saves
 * against a DB in Singapore from a backend in Oregon, so per-film
 * cost is ~0.1–0.25s, not milliseconds. Dry-run (read-only matching)
 * is fast, so it stays at 500/chunk (~8s each, verified live); write
 * drops to 50/chunk (~6–12s each, ~147 chunks, ~15–30 min total).
 * Matching is idempotent (TMDB/IMDb/QID/fuzzy), so if a chunk fails
 * part-way, re-running the whole import is safe: already-imported
 * films match instead of duplicating.
 */

import { useEffect, useState } from "react";
import { api, rehydrateSession } from "@/lib/api";
import { useAuthStore } from "@/stores/auth-store";
import type { ApiResponse, PagedResponse } from "@/lib/types";

const PAYLOAD_URL =
  "https://raw.githubusercontent.com/SravanMahanti/MOPO/main/scripts/wikidata-telugu-films-payload-2026-12-11.json";

interface ImportReport {
  createdContextOnly?: number;
  [key: string]: unknown;
}

/** Films per dry-run POST. Read-only matching is fast (~8s per 500,
 *  verified live Dec 12). */
const DRY_RUN_CHUNK_SIZE = 500;

/** Films per write POST. Write does many per-film saves across a
 *  cross-region DB link; 500/chunk 502'd at the proxy (~60s+), so
 *  50/chunk (~6–12s each, ~147 chunks) stays well under it. */
const WRITE_CHUNK_SIZE = 50;

function chunkFilms(films: unknown[], size: number): unknown[][] {
  const chunks: unknown[][] = [];
  for (let i = 0; i < films.length; i += size) {
    chunks.push(films.slice(i, i + size));
  }
  return chunks;
}

function formatElapsed(startedAt: number): string {
  const seconds = Math.floor((Date.now() - startedAt) / 1000);
  const minutes = Math.floor(seconds / 60);
  return minutes > 0 ? `${minutes}m ${seconds % 60}s` : `${seconds}s`;
}

/** Sum every numeric report field across chunk reports. */
function aggregateReports(reports: ImportReport[]): ImportReport {
  const total: ImportReport = { chunks: reports.length };
  for (const report of reports) {
    for (const [key, value] of Object.entries(report)) {
      if (typeof value === "number") {
        total[key] = (typeof total[key] === "number" ? total[key] : 0) + value;
      }
    }
  }
  return total;
}

interface Counts {
  total: number;
  displayTelugu: number;
  contextTelugu: number;
}

export default function AdminImportPage() {
  const { user, hydrated } = useAuthStore();
  const [busy, setBusy] = useState<"dry" | "write" | null>(null);
  const [dryResult, setDryResult] = useState<ImportReport | null>(null);
  const [writeResult, setWriteResult] = useState<ImportReport | null>(null);
  const [counts, setCounts] = useState<Counts | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [progress, setProgress] = useState<string | null>(null);
  // After a write attempt that failed part-way, a fresh dry-run reports
  // fewer new context films (some already landed), so the 400 lower
  // bound no longer applies — only the 1,500 sanity ceiling does.
  const [writeAttempted, setWriteAttempted] = useState(false);
  const [checkTimedOut, setCheckTimedOut] = useState(false);

  // /admin has no layout calling rehydrateSession() (only b2b/b2c layouts
  // and the homepage nav do), so on a direct load/reload `hydrated` would
  // stay false forever and this page would hang on "Checking sign-in…".
  // Trigger hydration here; rehydrateSession always sets hydrated in its
  // finally block. The timeout is a backstop so the page can never hang
  // indefinitely (e.g. cold backend) — it resolves to an error state.
  useEffect(() => {
    void rehydrateSession();
    const t = setTimeout(() => setCheckTimedOut(true), 20000);
    return () => clearTimeout(t);
  }, []);

  const gatePassed =
    dryResult != null &&
    typeof dryResult.createdContextOnly === "number" &&
    dryResult.createdContextOnly <= 1500 &&
    (dryResult.createdContextOnly >= 400 || writeAttempted);

  async function fetchPayload(): Promise<unknown[]> {
    const res = await fetch(PAYLOAD_URL);
    if (!res.ok) {
      throw new Error(`Payload fetch failed: HTTP ${res.status}`);
    }
    const films: unknown = await res.json();
    if (!Array.isArray(films)) {
      throw new Error("Payload is not a film array");
    }
    return films;
  }

  /**
   * POST the payload chunk by chunk, aggregating numeric report fields.
   * On a chunk failure, throws with the chunk position and the
   * aggregated-so-far counts attached to the message.
   */
  async function runChunked(dryRun: boolean): Promise<ImportReport> {
    const films = await fetchPayload();
    const chunks = chunkFilms(
      films,
      dryRun ? DRY_RUN_CHUNK_SIZE : WRITE_CHUNK_SIZE,
    );
    const reports: ImportReport[] = [];
    const startedAt = Date.now();
    for (let i = 0; i < chunks.length; i++) {
      setProgress(
        `${dryRun ? "Dry-run" : "Import"} chunk ${i + 1}/${chunks.length} ` +
          `(${chunks[i].length} films, elapsed ${formatElapsed(startedAt)})…`,
      );
      try {
        const res = await api.post<ApiResponse<ImportReport>>(
          "/api/v1/admin/wikidata-import",
          chunks[i],
          { params: { dryRun } },
        );
        reports.push(res.data);
      } catch (e) {
        const soFar =
          reports.length > 0
            ? ` Completed ${reports.length}/${chunks.length} chunks before ` +
              `the failure; aggregated so far: ` +
              JSON.stringify(aggregateReports(reports))
            : " No chunks completed.";
        throw new Error(
          `Chunk ${i + 1}/${chunks.length} failed: ` +
            (e instanceof Error ? e.message : "request failed") +
            "." +
            soFar,
        );
      }
    }
    setProgress(null);
    return aggregateReports(reports);
  }

  async function runDryRun() {
    setBusy("dry");
    setError(null);
    setWriteResult(null);
    setCounts(null);
    try {
      setDryResult(await runChunked(true));
    } catch (e) {
      setError(e instanceof Error ? e.message : "Dry-run failed");
    } finally {
      setBusy(null);
      setProgress(null);
    }
  }

  async function runWrite() {
    if (!gatePassed || busy != null || writeResult != null) return;
    setBusy("write");
    setWriteAttempted(true);
    setError(null);
    try {
      setWriteResult(await runChunked(false));
      const total = async (params: Record<string, string | number | boolean>) => {
        const page = await api.get<ApiResponse<PagedResponse<unknown>>>(
          "/api/v1/movies",
          { params },
        );
        return page.data.totalItems;
      };
      setCounts({
        total: await total({ size: 1 }),
        displayTelugu: await total({ originalLanguage: "te", size: 1 }),
        contextTelugu: await total({
          originalLanguage: "te",
          includeContext: true,
          size: 1,
        }),
      });
    } catch (e) {
      setError(
        (e instanceof Error ? e.message : "Import failed") +
          " — re-running the import is safe: matching is idempotent, so " +
          "already-imported films match instead of duplicating. Run the " +
          "dry-run again first; the gate counts will drop by whatever " +
          "already landed.",
      );
    } finally {
      setBusy(null);
      setProgress(null);
    }
  }

  if (!hydrated) {
    return (
      <main className="mx-auto max-w-3xl px-4 py-10">
        {checkTimedOut ? (
          <>
            <h1 className="text-2xl font-bold">Admin import</h1>
            <p className="mt-4 text-red-400">
              Sign-in check timed out (backend may still be waking up).{" "}
              <button
                type="button"
                className="underline"
                onClick={() => window.location.reload()}
              >
                Reload
              </button>{" "}
              or{" "}
              <a className="underline" href="/auth/login">
                sign in
              </a>{" "}
              as admin first.
            </p>
          </>
        ) : (
          <p>Checking sign-in…</p>
        )}
      </main>
    );
  }

  if (!user || user.role !== "ADMIN") {
    return (
      <main className="mx-auto max-w-3xl px-4 py-10">
        <h1 className="text-2xl font-bold">Admin import</h1>
        <p className="mt-4">
          Access denied. This page is for the MOPO admin account only.
          {!user && (
            <>
              {" "}
              <a className="underline" href="/auth/login">
                Sign in
              </a>{" "}
              as admin first.
            </>
          )}
        </p>
      </main>
    );
  }

  return (
    <main className="mx-auto max-w-3xl px-4 py-10">
      <h1 className="text-2xl font-bold">Wikidata context import</h1>
      <p className="mt-2 text-sm opacity-80">
        Imports the committed Telugu payload (7,311 films) into the
        context-only catalog tier. Dry-run runs in {DRY_RUN_CHUNK_SIZE}
        -film chunks; the write runs in {WRITE_CHUNK_SIZE}-film chunks
        (~147 requests, roughly 15–30 minutes — keep this tab open and
        watch the chunk progress) so no single request hits the proxy
        timeout. Dry-run first; the write button unlocks only when the
        dry-run reports 400–1,500 new context-only films. Matching is
        idempotent, so re-running after a partial failure is safe.
        Signed in as {user.email} (ADMIN).
      </p>

      <div className="mt-6 flex gap-3">
        <button
          type="button"
          onClick={runDryRun}
          disabled={busy != null}
          className="rounded bg-white/10 px-4 py-2 font-medium disabled:opacity-50"
        >
          {busy === "dry" ? "Running dry-run…" : "Run dry-run"}
        </button>
        <button
          type="button"
          onClick={runWrite}
          disabled={!gatePassed || busy != null || writeResult != null}
          className="rounded bg-red-700 px-4 py-2 font-medium text-white disabled:opacity-50"
        >
          {busy === "write" ? "Importing…" : "Run import (write)"}
        </button>
      </div>

      {dryResult != null && !gatePassed && (
        <p className="mt-4 text-amber-400">
          Dry-run gate not passed: createdContextOnly ={" "}
          {String(dryResult.createdContextOnly)} (expected 400–1,500). Write
          stays disabled.
        </p>
      )}
      {progress && <p className="mt-4 text-sm opacity-80">{progress}</p>}
      {error && <p className="mt-4 text-red-400">{error}</p>}

      {dryResult != null && (
        <section className="mt-6">
          <h2 className="font-semibold">Dry-run result</h2>
          <pre className="mt-2 overflow-auto rounded bg-black/40 p-4 text-xs">
            {JSON.stringify(dryResult, null, 2)}
          </pre>
        </section>
      )}

      {writeResult != null && (
        <section className="mt-6">
          <h2 className="font-semibold">Import result</h2>
          <pre className="mt-2 overflow-auto rounded bg-black/40 p-4 text-xs">
            {JSON.stringify(writeResult, null, 2)}
          </pre>
        </section>
      )}

      {counts != null && (
        <section className="mt-6">
          <h2 className="font-semibold">Final catalog counts</h2>
          <ul className="mt-2 text-sm">
            <li>Total movies: {counts.total}</li>
            <li>Telugu display tier: {counts.displayTelugu}</li>
            <li>Telugu incl. context tier: {counts.contextTelugu}</li>
          </ul>
        </section>
      )}
    </main>
  );
}
