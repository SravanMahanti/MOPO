"use client";

/**
 * Curated X embeds ("Producer picks").
 *
 * Rules enforced here:
 * - Only canonical x.com/twitter.com /status/<id> URLs are accepted;
 *   pasted embed HTML is never taken from the user (XSS hole).
 * - The only HTML injected is the oEmbed markup the SERVER returned.
 * - widgets.js is loaded exactly once per page (module-level singleton),
 *   lazily, when the first embed scrolls near the viewport.
 * - Dead/missing embeds fall back to a plain blockquote + link.
 * - Labelled as curated picks — this is not neutral buzz measurement.
 */

import { useEffect, useRef, useState } from "react";
import { ExternalLink, Loader2, Plus, Trash2 } from "lucide-react";
import {
  addEmbed,
  deleteEmbed,
  validateXPostUrl,
  type CuratedEmbed,
} from "@/lib/buzz-api";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { BuzzPanel, PanelEmpty } from "./buzz-ui";

declare global {
  interface Window {
    twttr?: {
      widgets?: { load: (el?: HTMLElement) => void };
      ready?: (cb: (twttr: NonNullable<Window["twttr"]>) => void) => void;
    };
  }
}

let widgetsPromise: Promise<void> | null = null;
function loadWidgetsJs(): Promise<void> {
  if (typeof window === "undefined") return Promise.resolve();
  if (window.twttr?.widgets) return Promise.resolve();
  if (!widgetsPromise) {
    widgetsPromise = new Promise<void>((resolve) => {
      const existing = document.querySelector<HTMLScriptElement>(
        'script[src="https://platform.twitter.com/widgets.js"]'
      );
      if (existing) {
        existing.addEventListener("load", () => resolve(), { once: true });
        existing.addEventListener("error", () => resolve(), { once: true });
        return;
      }
      const script = document.createElement("script");
      script.src = "https://platform.twitter.com/widgets.js";
      script.async = true;
      script.charset = "utf-8";
      script.onload = () => resolve();
      script.onerror = () => resolve(); // fallback blockquote stays visible
      document.head.appendChild(script);
    });
  }
  return widgetsPromise;
}

function EmbedCard({
  embed,
  onRemove,
  removing,
}: {
  embed: CuratedEmbed;
  onRemove: (embed: CuratedEmbed) => void;
  removing: boolean;
}) {
  const hostRef = useRef<HTMLDivElement>(null);
  const [enhanced, setEnhanced] = useState(false);
  const dead = embed.status === "dead" || !embed.html;

  useEffect(() => {
    if (dead) return;
    const host = hostRef.current;
    if (!host) return;
    let cancelled = false;

    const enhance = () => {
      // Presentation attrs only; the post markup itself is server-returned.
      const quote = host.querySelector("blockquote.twitter-tweet");
      quote?.setAttribute("data-theme", "dark");
      quote?.setAttribute("data-dnt", "true");
      loadWidgetsJs().then(() => {
        if (cancelled) return;
        window.twttr?.widgets?.load(host);
        // widgets.js swaps the blockquote for an iframe; if it never does
        // (blocked script, deleted post), the blockquote+link remains.
        window.setTimeout(() => {
          if (!cancelled && host.querySelector("iframe")) setEnhanced(true);
        }, 4000);
      });
    };

    if (typeof IntersectionObserver === "undefined") {
      enhance();
      return () => {
        cancelled = true;
      };
    }
    const observer = new IntersectionObserver(
      (entries) => {
        if (entries.some((e) => e.isIntersecting)) {
          observer.disconnect();
          enhance();
        }
      },
      { rootMargin: "400px" }
    );
    observer.observe(host);
    return () => {
      cancelled = true;
      observer.disconnect();
    };
  }, [dead, embed.html]);

  return (
    <li className="min-w-0 rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-black/30 p-3">
      {dead ? (
        <blockquote className="text-sm text-[var(--mopo-text-secondary)]">
          <p className="break-words">
            {embed.authorName
              ? `Post by ${embed.authorName}${embed.authorHandle ? ` (@${embed.authorHandle.replace(/^@/, "")})` : ""}`
              : "Curated X post"}
            {embed.status === "dead"
              ? " — this post is no longer available on X."
              : " — preview unavailable."}
          </p>
          <a
            href={embed.url}
            target="_blank"
            rel="noopener noreferrer"
            className="mt-1 inline-flex items-center gap-1 font-semibold text-[var(--mopo-accent)] hover:underline"
          >
            View on X <ExternalLink className="h-3.5 w-3.5" aria-hidden />
          </a>
        </blockquote>
      ) : (
        <div
          ref={hostRef}
          className="min-w-0 overflow-x-auto [&_iframe]:max-w-full"
          data-enhanced={enhanced || undefined}
          // Server-returned oEmbed HTML only — never user-pasted markup.
          dangerouslySetInnerHTML={{ __html: embed.html as string }}
        />
      )}
      <div className="mt-2 flex items-center justify-between gap-2">
        <a
          href={embed.url}
          target="_blank"
          rel="noopener noreferrer"
          className="min-w-0 truncate text-xs text-[var(--mopo-text-secondary)] hover:underline"
        >
          {embed.url}
        </a>
        <Button
          variant="ghost"
          size="sm"
          className="shrink-0 text-red-400 hover:text-red-300"
          disabled={removing}
          onClick={() => onRemove(embed)}
          aria-label={`Remove curated post ${embed.url}`}
        >
          {removing ? (
            <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden />
          ) : (
            <Trash2 className="h-3.5 w-3.5" aria-hidden />
          )}
          Remove
        </Button>
      </div>
    </li>
  );
}

export function XEmbeds({
  movieId,
  embeds,
  onChange,
}: {
  movieId: string;
  embeds: CuratedEmbed[];
  onChange: (embeds: CuratedEmbed[]) => void;
}) {
  const [draft, setDraft] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [adding, setAdding] = useState(false);
  const [removingId, setRemovingId] = useState<string | null>(null);

  async function handleAdd() {
    const check = validateXPostUrl(draft);
    if (!check.ok) {
      setError(check.error);
      return;
    }
    if (embeds.some((e) => e.url === check.url)) {
      setError("That post is already in Producer picks.");
      return;
    }
    setError(null);
    setAdding(true);
    try {
      const created = await addEmbed(movieId, check.url);
      onChange([created, ...embeds]);
      setDraft("");
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not add that post.");
    } finally {
      setAdding(false);
    }
  }

  async function handleRemove(embed: CuratedEmbed) {
    setRemovingId(embed.id);
    setError(null);
    try {
      await deleteEmbed(movieId, embed.id);
      onChange(embeds.filter((e) => e.id !== embed.id));
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not remove that post.");
    } finally {
      setRemovingId(null);
    }
  }

  return (
    <BuzzPanel
      title="Producer picks — posts on X"
      subtitle="Hand-picked by you, shown via X's official embed. Curated praise is not a buzz measurement; sentiment above comes from YouTube comments only."
    >
      <div className="space-y-4">
        <div>
          <label
            htmlFor="buzz-x-url"
            className="mb-1.5 block text-sm font-semibold text-[var(--mopo-text-primary)]"
          >
            Add a post by URL
          </label>
          <div className="flex flex-col gap-2 sm:flex-row">
            <Input
              id="buzz-x-url"
              type="url"
              inputMode="url"
              placeholder="https://x.com/handle/status/1234567890"
              value={draft}
              onChange={(e) => setDraft(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === "Enter") void handleAdd();
              }}
              className="min-w-0 flex-1"
              aria-invalid={error !== null}
            />
            <Button onClick={() => void handleAdd()} disabled={adding || draft.trim() === ""}>
              {adding ? (
                <Loader2 className="h-4 w-4 animate-spin" aria-hidden />
              ) : (
                <Plus className="h-4 w-4" aria-hidden />
              )}
              Add pick
            </Button>
          </div>
          {error && (
            <p className="mt-1.5 break-words text-sm text-red-400" role="alert">
              {error}
            </p>
          )}
          <p className="mt-1.5 text-xs text-[var(--mopo-text-secondary)]">
            Public posts only. Paste the post URL — embed code is never accepted.
          </p>
        </div>

        {embeds.length === 0 ? (
          <PanelEmpty
            title="No producer picks yet"
            detail="Paste a public X post about this film — your own announcement, a critic's reaction, a fan moment — and it will appear here."
          />
        ) : (
          <ul className="grid grid-cols-1 gap-3 xl:grid-cols-2">
            {embeds.map((embed) => (
              <EmbedCard
                key={embed.id}
                embed={embed}
                onRemove={(e) => void handleRemove(e)}
                removing={removingId === embed.id}
              />
            ))}
          </ul>
        )}
      </div>
    </BuzzPanel>
  );
}
