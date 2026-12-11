"use client";

/** Tracked-movie selector, add-movie form, phase indicator, ingest trigger. */

import { useState } from "react";
import { Clapperboard, Loader2, Plus, RefreshCw } from "lucide-react";
import type {
  BuzzPhase,
  IngestStatus,
  NewTrackedMovie,
  TrackedMovie,
} from "@/lib/buzz-api";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { cn } from "@/lib/utils";
import { fmtWhen } from "./buzz-ui";

const PHASES: Array<{ key: Exclude<BuzzPhase, "unknown">; label: string }> = [
  { key: "pre", label: "Pre-release" },
  { key: "release", label: "Release week" },
  { key: "post", label: "Post-release" },
];

export function PhaseIndicator({ movie }: { movie: TrackedMovie }) {
  return (
    <div className="flex flex-wrap items-center gap-2" aria-label={`Phase: ${movie.phase}`}>
      {PHASES.map((p) => (
        <span
          key={p.key}
          className={cn(
            "rounded-full border px-2.5 py-1 text-xs font-bold",
            movie.phase === p.key
              ? "border-[var(--mopo-primary)] bg-[var(--mopo-primary)] text-white"
              : "border-[var(--mopo-border)] text-[var(--mopo-text-secondary)]"
          )}
          aria-current={movie.phase === p.key ? "step" : undefined}
        >
          {p.label}
        </span>
      ))}
      {movie.phase === "unknown" && (
        <span className="text-xs text-[var(--mopo-text-secondary)]">
          Add a release date to see the phase.
        </span>
      )}
      {movie.releaseDate && (
        <span className="text-xs text-[var(--mopo-text-secondary)]">
          Releases {movie.releaseDate}
        </span>
      )}
    </div>
  );
}

export function MovieSelector({
  movies,
  selectedId,
  onSelect,
}: {
  movies: TrackedMovie[];
  selectedId: string | null;
  onSelect: (id: string) => void;
}) {
  if (movies.length === 0) return null;
  return (
    <div className="flex flex-wrap gap-2" role="tablist" aria-label="Tracked movies">
      {movies.map((m) => (
        <button
          key={m.id}
          role="tab"
          aria-selected={m.id === selectedId}
          onClick={() => onSelect(m.id)}
          className={cn(
            "max-w-full truncate rounded-full border px-3.5 py-1.5 text-sm font-semibold transition-colors",
            m.id === selectedId
              ? "border-[var(--mopo-accent)] bg-[var(--mopo-accent)]/15 text-[var(--mopo-accent)]"
              : "border-[var(--mopo-border)] text-[var(--mopo-text-secondary)] hover:text-[var(--mopo-text-primary)]"
          )}
        >
          {m.title}
          {m.teluguTitle ? <span className="opacity-70"> · {m.teluguTitle}</span> : null}
        </button>
      ))}
    </div>
  );
}

export function AddMovieForm({
  onAdd,
  adding,
  error,
}: {
  onAdd: (input: NewTrackedMovie) => Promise<boolean>;
  adding: boolean;
  error: string | null;
}) {
  const [open, setOpen] = useState(false);
  const [title, setTitle] = useState("");
  const [teluguTitle, setTeluguTitle] = useState("");
  const [hero, setHero] = useState("");
  const [releaseDate, setReleaseDate] = useState("");
  const [localError, setLocalError] = useState<string | null>(null);

  async function submit() {
    if (title.trim() === "") {
      setLocalError("Movie title is required.");
      return;
    }
    setLocalError(null);
    const ok = await onAdd({
      title: title.trim(),
      teluguTitle: teluguTitle.trim() || undefined,
      hero: hero.trim() || undefined,
      releaseDate: releaseDate || undefined,
    });
    if (ok) {
      setTitle("");
      setTeluguTitle("");
      setHero("");
      setReleaseDate("");
      setOpen(false);
    }
  }

  if (!open) {
    return (
      <Button variant="outline" onClick={() => setOpen(true)}>
        <Plus className="h-4 w-4" aria-hidden /> Track a movie
      </Button>
    );
  }

  const field = "space-y-1.5";
  const label = "block text-sm font-semibold text-[var(--mopo-text-primary)]";
  return (
    <form
      className="w-full min-w-0 rounded-[var(--radius-lg)] border border-[var(--mopo-border)] bg-black/30 p-4"
      onSubmit={(e) => {
        e.preventDefault();
        void submit();
      }}
    >
      <p className="mb-3 flex items-center gap-2 font-bold text-[var(--mopo-text-primary)]">
        <Clapperboard className="h-4 w-4 text-[var(--mopo-accent)]" aria-hidden />
        Track a movie
      </p>
      <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
        <div className={field}>
          <label htmlFor="buzz-title" className={label}>
            Title *
          </label>
          <Input
            id="buzz-title"
            value={title}
            onChange={(e) => setTitle(e.target.value)}
            placeholder="e.g. Kalki 2898 AD"
            required
          />
        </div>
        <div className={field}>
          <label htmlFor="buzz-telugu-title" className={label}>
            Telugu title
          </label>
          <Input
            id="buzz-telugu-title"
            value={teluguTitle}
            onChange={(e) => setTeluguTitle(e.target.value)}
            placeholder="Title in Telugu script (helps search matching)"
          />
        </div>
        <div className={field}>
          <label htmlFor="buzz-hero" className={label}>
            Hero
          </label>
          <Input
            id="buzz-hero"
            value={hero}
            onChange={(e) => setHero(e.target.value)}
            placeholder="Lead actor name"
          />
        </div>
        <div className={field}>
          <label htmlFor="buzz-release" className={label}>
            Release date
          </label>
          <Input
            id="buzz-release"
            type="date"
            value={releaseDate}
            onChange={(e) => setReleaseDate(e.target.value)}
            className="[color-scheme:dark]"
          />
        </div>
      </div>
      {(localError || error) && (
        <p className="mt-3 break-words text-sm text-red-400" role="alert">
          {localError ?? error}
        </p>
      )}
      <div className="mt-4 flex flex-wrap gap-2">
        <Button type="submit" disabled={adding}>
          {adding && <Loader2 className="h-4 w-4 animate-spin" aria-hidden />}
          Start tracking
        </Button>
        <Button type="button" variant="ghost" onClick={() => setOpen(false)} disabled={adding}>
          Cancel
        </Button>
      </div>
    </form>
  );
}

export function IngestControls({
  ingest,
  running,
  resultMessage,
  onIngest,
}: {
  ingest: IngestStatus;
  running: boolean;
  resultMessage: string | null;
  onIngest: () => void;
}) {
  const disabled = ingest.enabled === false;
  const lastRun = fmtWhen(ingest.lastRunAt);
  return (
    <div className="flex min-w-0 flex-col gap-1.5">
      <div className="flex flex-wrap items-center gap-2">
        <Button onClick={onIngest} disabled={disabled || running}>
          {running ? (
            <Loader2 className="h-4 w-4 animate-spin" aria-hidden />
          ) : (
            <RefreshCw className="h-4 w-4" aria-hidden />
          )}
          {running ? "Ingesting…" : "Run ingest now"}
        </Button>
        {disabled && <Badge variant="warning">Ingestion disabled</Badge>}
        {ingest.quotaUsedToday !== null && ingest.quotaLimitToday !== null && (
          <span className="text-xs text-[var(--mopo-text-secondary)]">
            YouTube search quota today: {ingest.quotaUsedToday}/{ingest.quotaLimitToday}
          </span>
        )}
        {lastRun && (
          <span className="text-xs text-[var(--mopo-text-secondary)]">Last run {lastRun}</span>
        )}
      </div>
      {disabled && (
        <p className="break-words text-sm text-[var(--mopo-accent)]">
          {ingest.reason ??
            "Ingestion is disabled on the server — no YouTube API key is configured. Panels below show whatever data already exists; nothing new will arrive until it is enabled."}
        </p>
      )}
      {!disabled && ingest.enabled === null && (
        <p className="text-xs text-[var(--mopo-text-secondary)]">
          Ingestion pulls fresh YouTube videos and comments for this film. It uses shared
          daily YouTube search quota, so avoid repeated runs.
        </p>
      )}
      {resultMessage && (
        <p className="break-words text-sm text-[var(--mopo-text-secondary)]" role="status">
          {resultMessage}
        </p>
      )}
    </div>
  );
}
