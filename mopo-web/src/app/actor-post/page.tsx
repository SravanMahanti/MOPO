"use client";

import { Suspense, useEffect, useState } from "react";
import { useSearchParams } from "next/navigation";
import Link from "next/link";
import { motion } from "framer-motion";
import { BadgeCheck, CheckCircle2, AlertTriangle, Send, Clapperboard } from "lucide-react";
import { API_BASE } from "@/lib/api";
import type { ApiResponse, Movie } from "@/lib/types";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { SiteNav } from "@/components/site-nav";
import { SiteFooter } from "@/components/site-footer";

/**
 * P1c — verified-actor posting page: /actor-post?token=…
 *
 * The link is single-use and expires after 7 days. GET
 * /api/v1/actor-post?token=… validates it (returns actor + the movies the
 * actor is in + expiresAt; 401 when invalid/used/expired — shown as a
 * clear error here, never a login redirect). The actor picks one of their
 * movies, a type, a title and a YouTube/Instagram URL, then publishes via
 * POST /api/v1/actor-post?token=… (CSRF header from the XSRF-TOKEN cookie,
 * like any POST). On success the token is used up and a confirmation shows.
 *
 * No login anywhere on this page — the token IS the credential.
 */

interface ActorPostValidation {
  actor: { id: number; name: string; verified: boolean };
  movies: Movie[];
  expiresAt: string;
}

const POST_TYPES = ["TRAILER", "TEASER", "INTERVIEW", "EVENT"] as const;

function getXsrfTokenFromCookie(): string | null {
  if (typeof document === "undefined") return null;
  const match = document.cookie.match(/(?:^|;\s*)XSRF-TOKEN=([^;]*)/);
  return match ? decodeURIComponent(match[1]) : null;
}

async function ensureCsrfToken(): Promise<string | null> {
  const fromCookie = getXsrfTokenFromCookie();
  if (fromCookie) return fromCookie;
  try {
    await fetch(`${API_BASE}/api/v1/auth/csrf`, { credentials: "include" });
  } catch {
    // Fall through — the POST will fail clearly if CSRF is unavailable.
  }
  return getXsrfTokenFromCookie();
}

function ActorPostInner() {
  const searchParams = useSearchParams();
  const token = searchParams.get("token") ?? "";

  const [validating, setValidating] = useState(true);
  const [validation, setValidation] = useState<ActorPostValidation | null>(null);
  const [validationError, setValidationError] = useState<string | null>(null);

  const [movieId, setMovieId] = useState("");
  const [type, setType] = useState<(typeof POST_TYPES)[number]>("TRAILER");
  const [title, setTitle] = useState("");
  const [url, setUrl] = useState("");
  const [publishing, setPublishing] = useState(false);
  const [publishError, setPublishError] = useState<string | null>(null);
  const [published, setPublished] = useState(false);

  useEffect(() => {
    if (!token) {
      setValidating(false);
      setValidationError("This page needs a posting link. Ask MOPO for a fresh actor posting link.");
      return;
    }
    let cancelled = false;
    (async () => {
      try {
        const res = await fetch(
          `${API_BASE}/api/v1/actor-post?token=${encodeURIComponent(token)}`,
          { credentials: "include" },
        );
        if (cancelled) return;
        if (res.status === 401) {
          setValidationError(
            "This posting link is invalid, already used, or expired. Ask MOPO for a fresh link.",
          );
          setValidating(false);
          return;
        }
        if (!res.ok) {
          setValidationError("This posting link could not be checked just now. Please try again.");
          setValidating(false);
          return;
        }
        const body = (await res.json()) as ApiResponse<ActorPostValidation>;
        if (!body?.success || !body.data?.actor) {
          setValidationError("This posting link could not be checked just now. Please try again.");
        } else {
          setValidation(body.data);
          if (body.data.movies.length > 0) setMovieId(String(body.data.movies[0].id));
        }
      } catch {
        if (!cancelled) {
          setValidationError("This posting link could not be checked just now. Please try again.");
        }
      } finally {
        if (!cancelled) setValidating(false);
      }
    })();
    return () => {
      cancelled = true;
    };
  }, [token]);

  const onPublish = async () => {
    setPublishError(null);
    setPublishing(true);
    try {
      const csrf = await ensureCsrfToken();
      const res = await fetch(
        `${API_BASE}/api/v1/actor-post?token=${encodeURIComponent(token)}`,
        {
          method: "POST",
          credentials: "include",
          headers: {
            "Content-Type": "application/json",
            ...(csrf ? { "X-XSRF-TOKEN": csrf } : {}),
          },
          body: JSON.stringify({
            movieId: Number(movieId),
            type,
            title: title.trim(),
            url: url.trim(),
          }),
        },
      );
      const body = (await res.json().catch(() => null)) as ApiResponse<unknown> | null;
      if (!res.ok) {
        setPublishError(
          body?.error || "Could not publish this post. Check the link and try again.",
        );
        return;
      }
      setPublished(true);
    } catch {
      setPublishError("Could not publish this post. Check your connection and try again.");
    } finally {
      setPublishing(false);
    }
  };

  const canPublish =
    movieId !== "" && title.trim() !== "" && url.trim() !== "" && !publishing;

  return (
    <div className="mx-auto max-w-2xl px-4 py-10">
      <motion.div initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }}>
        <p className="text-xs font-semibold uppercase tracking-widest text-[var(--mopo-muted)]">
          MOPO · For actors
        </p>
        <h1 className="mt-2 text-3xl font-extrabold tracking-tight">Post a promotion</h1>
        <p className="mt-2 text-sm leading-relaxed text-[var(--mopo-text-secondary)]">
          Share a trailer, teaser, interview or event with Movie Lovers — no
          signup or password needed. This link works once and expires{" "}
          {validation?.expiresAt
            ? `on ${new Date(validation.expiresAt).toLocaleDateString(undefined, {
                month: "long",
                day: "numeric",
                year: "numeric",
              })}`
            : "after 7 days"}
          .
        </p>

        {validating ? (
          <div className="mt-8 space-y-3">
            <Skeleton className="h-12 w-full rounded-lg" />
            <Skeleton className="h-12 w-full rounded-lg" />
            <Skeleton className="h-12 w-2/3 rounded-lg" />
            <p className="text-sm text-[var(--mopo-muted)]">Checking your posting link…</p>
          </div>
        ) : validationError ? (
          <div className="mt-8 rounded-[var(--radius-lg)] border border-[var(--mopo-border)] bg-[var(--mopo-card-bg-start)] p-6">
            <div className="flex items-start gap-3">
              <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0 text-[var(--mopo-primary)]" />
              <div>
                <h2 className="font-bold">This link can&apos;t be used</h2>
                <p className="mt-1 text-sm leading-relaxed text-[var(--mopo-text-secondary)]">
                  {validationError}
                </p>
                <Link
                  href="/"
                  className="mt-3 inline-block text-sm font-semibold text-[var(--mopo-primary)] hover:underline"
                >
                  Back to MOPO →
                </Link>
              </div>
            </div>
          </div>
        ) : published ? (
          <div className="mt-8 rounded-[var(--radius-lg)] border border-[var(--mopo-border)] bg-[var(--mopo-card-bg-start)] p-6">
            <div className="flex items-start gap-3">
              <CheckCircle2 className="mt-0.5 h-5 w-5 shrink-0 text-[var(--mopo-accent)]" />
              <div>
                <h2 className="font-bold">Published!</h2>
                <p className="mt-1 text-sm leading-relaxed text-[var(--mopo-text-secondary)]">
                  Your {type.toLowerCase()} is now live on the movie page for
                  Movie Lovers to watch and share. This link has been used up
                  — ask MOPO for a new one to post again.
                </p>
                <Link
                  href={movieId ? `/b2c/movies/${movieId}` : "/"}
                  className="mt-3 inline-block text-sm font-semibold text-[var(--mopo-primary)] hover:underline"
                >
                  View the movie page →
                </Link>
              </div>
            </div>
          </div>
        ) : validation ? (
          <div className="mt-8 space-y-5">
            <div className="flex items-center gap-3 rounded-[var(--radius-lg)] border border-[var(--mopo-border)] bg-[var(--mopo-card-bg-start)] p-4">
              <span className="flex h-10 w-10 items-center justify-center rounded-full bg-[var(--mopo-accent)]/15 text-[var(--mopo-accent)]">
                <BadgeCheck className="h-5 w-5" />
              </span>
              <div>
                <p className="font-bold">{validation.actor.name}</p>
                <p className="text-xs text-[var(--mopo-muted)]">Verified actor</p>
              </div>
            </div>

            {validation.movies.length === 0 ? (
              <div className="rounded-[var(--radius-lg)] border border-[var(--mopo-border)] p-6 text-sm text-[var(--mopo-muted)]">
                MOPO doesn&apos;t have any movies listed for you yet, so there
                is nothing to post against. Ask MOPO to add your films first.
              </div>
            ) : (
              <>
                <div>
                  <label
                    htmlFor="actor-post-movie"
                    className="mb-2 block text-xs font-medium text-[var(--mopo-text-secondary)]"
                  >
                    Movie
                  </label>
                  <select
                    id="actor-post-movie"
                    value={movieId}
                    onChange={(e) => setMovieId(e.target.value)}
                    className="w-full rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] px-3 py-2.5 text-sm focus:outline-none focus:ring-2 focus:ring-[var(--mopo-primary)]/20"
                  >
                    {validation.movies.map((m) => (
                      <option key={m.id} value={m.id}>
                        {m.title}
                        {m.releaseDate ? ` (${m.releaseDate.slice(0, 4)})` : ""}
                      </option>
                    ))}
                  </select>
                  {movieId && (
                    <div className="mt-3 flex gap-3">
                      {validation.movies
                        .filter((m) => String(m.id) === movieId)
                        .map((m) => (
                          <div key={m.id} className="flex items-center gap-3">
                            {m.posterUrl ? (
                              <img
                                src={m.posterUrl}
                                alt={m.title}
                                className="h-16 w-11 rounded object-cover"
                              />
                            ) : (
                              <span className="flex h-16 w-11 items-center justify-center rounded bg-[var(--mopo-input-bg)]">
                                <Clapperboard className="h-5 w-5 text-[var(--mopo-muted)]" />
                              </span>
                            )}
                            <span className="text-sm font-semibold">{m.title}</span>
                          </div>
                        ))}
                    </div>
                  )}
                </div>

                <div>
                  <span className="mb-2 block text-xs font-medium text-[var(--mopo-text-secondary)]">
                    Type
                  </span>
                  <div className="flex flex-wrap gap-2" role="radiogroup" aria-label="Post type">
                    {POST_TYPES.map((t) => (
                      <button
                        key={t}
                        type="button"
                        role="radio"
                        aria-checked={type === t}
                        onClick={() => setType(t)}
                        className={`rounded-full px-4 py-2 text-sm font-semibold transition-colors ${
                          type === t
                            ? "bg-[var(--mopo-primary)] text-white"
                            : "border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] text-[var(--mopo-text-secondary)] hover:border-[var(--mopo-primary)]"
                        }`}
                      >
                        {t.charAt(0) + t.slice(1).toLowerCase()}
                      </button>
                    ))}
                  </div>
                </div>

                <div>
                  <label
                    htmlFor="actor-post-title"
                    className="mb-2 block text-xs font-medium text-[var(--mopo-text-secondary)]"
                  >
                    Title
                  </label>
                  <input
                    id="actor-post-title"
                    type="text"
                    value={title}
                    onChange={(e) => setTitle(e.target.value)}
                    placeholder="e.g. RRR — Official Trailer"
                    className="w-full rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] px-3 py-2.5 text-sm placeholder:text-[var(--mopo-muted)] focus:outline-none focus:ring-2 focus:ring-[var(--mopo-primary)]/20"
                  />
                </div>

                <div>
                  <label
                    htmlFor="actor-post-url"
                    className="mb-2 block text-xs font-medium text-[var(--mopo-text-secondary)]"
                  >
                    YouTube or Instagram link
                  </label>
                  <input
                    id="actor-post-url"
                    type="url"
                    value={url}
                    onChange={(e) => setUrl(e.target.value)}
                    placeholder="https://www.youtube.com/watch?v=… or https://www.instagram.com/reel/…"
                    className="w-full rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] px-3 py-2.5 text-sm placeholder:text-[var(--mopo-muted)] focus:outline-none focus:ring-2 focus:ring-[var(--mopo-primary)]/20"
                  />
                  <p className="mt-1 text-xs text-[var(--mopo-muted)]">
                    YouTube video links and Instagram posts / Reels only.
                  </p>
                </div>

                {publishError && (
                  <p className="rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)]/60 px-3 py-2 text-sm text-[var(--mopo-primary)]">
                    {publishError}
                  </p>
                )}

                <Button onClick={onPublish} disabled={!canPublish} loading={publishing} className="w-full justify-center">
                  <Send className="h-4 w-4" /> Publish
                </Button>
                <p className="text-center text-xs text-[var(--mopo-muted)]">
                  Publishing uses up this link — it can only be used once.
                </p>
              </>
            )}
          </div>
        ) : null}
      </motion.div>
    </div>
  );
}

export default function ActorPostPage() {
  return (
    <div className="min-h-screen bg-[#0A0A0A] text-[#F5F1E8]">
      <SiteNav />
      <Suspense>
        <ActorPostInner />
      </Suspense>
      <SiteFooter />
    </div>
  );
}
