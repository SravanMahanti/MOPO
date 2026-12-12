"use client";

/**
 * Admin Wikidata context-catalog import (/admin/import).
 *
 * Minimal operator page (Dec 11, 2026): the import endpoint existed but
 * there was no UI to run it. ADMIN only — the backend enforces the role on
 * POST /api/v1/admin/wikidata-import regardless of what this page shows.
 *
 * Flow: "Run dry-run" fetches the committed payload and POSTs it with
 * dryRun=true, showing the full JSON report. "Run import (write)" stays
 * disabled until a dry-run reports createdContextOnly in [400, 1500] (the
 * sanity gate agreed before the first run), then POSTs dryRun=false once
 * and shows the report plus final catalog counts.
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
    dryResult.createdContextOnly >= 400 &&
    dryResult.createdContextOnly <= 1500;

  async function fetchPayload(): Promise<unknown> {
    const res = await fetch(PAYLOAD_URL);
    if (!res.ok) {
      throw new Error(`Payload fetch failed: HTTP ${res.status}`);
    }
    return res.json();
  }

  async function runDryRun() {
    setBusy("dry");
    setError(null);
    setWriteResult(null);
    setCounts(null);
    try {
      const films = await fetchPayload();
      const res = await api.post<ApiResponse<ImportReport>>(
        "/api/v1/admin/wikidata-import",
        films,
        { params: { dryRun: true } },
      );
      setDryResult(res.data);
    } catch (e) {
      setError(e instanceof Error ? e.message : "Dry-run failed");
    } finally {
      setBusy(null);
    }
  }

  async function runWrite() {
    if (!gatePassed || busy != null || writeResult != null) return;
    setBusy("write");
    setError(null);
    try {
      const films = await fetchPayload();
      const res = await api.post<ApiResponse<ImportReport>>(
        "/api/v1/admin/wikidata-import",
        films,
        { params: { dryRun: false } },
      );
      setWriteResult(res.data);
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
          " — note: a timeout may still have committed server-side; check catalog counts before retrying.",
      );
    } finally {
      setBusy(null);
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
        context-only catalog tier. Dry-run first; the write button unlocks
        only when the dry-run reports 400–1,500 new context-only films.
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
