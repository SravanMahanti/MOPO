"use client";

/**
 * Visible-comment sentiment. Always shown with sample size, 95% CI and the
 * uncertain share — never as a bare percentage, and never with invented
 * numbers when nothing has been classified yet.
 */

import type { SentimentSummary } from "@/lib/buzz-api";
import { BuzzPanel, PanelEmpty, fmtCount, pct } from "./buzz-ui";

const SEGMENTS = [
  { key: "positiveShare", label: "Positive", color: "#22c55e" },
  { key: "neutralShare", label: "Neutral", color: "#737373" },
  { key: "negativeShare", label: "Negative", color: "#E50914" },
  { key: "uncertainShare", label: "Uncertain", color: "#E8B84B" },
] as const;

export function SentimentPanel({ sentiment }: { sentiment: SentimentSummary | null }) {
  return (
    <BuzzPanel
      title="Comment sentiment"
      subtitle="Visible YouTube comments about this film, classified by AI. Not a survey of all viewers."
    >
      {!sentiment || sentiment.n === 0 ? (
        <PanelEmpty
          title="No classified comments yet"
          detail="Run an ingest to sample and classify comments. Sentiment appears here with its sample size and confidence interval once there is real data."
        />
      ) : (
        <div className="space-y-4">
          <div className="flex flex-wrap items-baseline gap-x-3 gap-y-1">
            <span className="text-4xl font-extrabold text-[var(--mopo-text-primary)]">
              {pct(sentiment.positiveShare)}
            </span>
            <span className="text-sm text-[var(--mopo-text-secondary)]">
              positive
              {sentiment.ci95Low !== null && sentiment.ci95High !== null && (
                <>
                  {" "}
                  (95% CI {pct(sentiment.ci95Low)}–{pct(sentiment.ci95High)})
                </>
              )}
            </span>
          </div>

          <div
            className="flex h-3 w-full overflow-hidden rounded-full bg-white/5"
            role="img"
            aria-label={SEGMENTS.map(
              (s) => `${s.label} ${pct(sentiment[s.key])}`
            ).join(", ")}
          >
            {SEGMENTS.map((s) => {
              const v = sentiment[s.key];
              if (v === null || v <= 0) return null;
              return (
                <div
                  key={s.key}
                  style={{ width: `${v * 100}%`, backgroundColor: s.color }}
                  className="h-full shrink-0"
                />
              );
            })}
          </div>

          <ul className="grid grid-cols-2 gap-2 text-sm sm:grid-cols-4">
            {SEGMENTS.map((s) => (
              <li key={s.key} className="min-w-0">
                <span
                  className="mr-1.5 inline-block h-2.5 w-2.5 rounded-sm align-middle"
                  style={{ backgroundColor: s.color }}
                  aria-hidden
                />
                <span className="text-[var(--mopo-text-secondary)]">{s.label}</span>{" "}
                <span className="font-semibold text-[var(--mopo-text-primary)]">
                  {pct(sentiment[s.key])}
                </span>
              </li>
            ))}
          </ul>

          <dl className="space-y-1 border-t border-[var(--mopo-border)] pt-3 text-sm text-[var(--mopo-text-secondary)]">
            <div className="flex flex-wrap justify-between gap-x-4">
              <dt>Comments classified (n)</dt>
              <dd className="font-semibold text-[var(--mopo-text-primary)]">
                {fmtCount(sentiment.n)}
                {sentiment.windowLabel ? ` · ${sentiment.windowLabel}` : ""}
              </dd>
            </div>
            {sentiment.uncertainShare !== null && (
              <div className="flex flex-wrap justify-between gap-x-4">
                <dt>Uncertain (excluded from headline)</dt>
                <dd className="font-semibold text-[var(--mopo-text-primary)]">
                  {pct(sentiment.uncertainShare)}
                </dd>
              </div>
            )}
            {sentiment.duplicationRate !== null && (
              <div className="flex flex-wrap justify-between gap-x-4">
                <dt>Copy-paste / near-duplicate share</dt>
                <dd className="font-semibold text-[var(--mopo-text-primary)]">
                  {pct(sentiment.duplicationRate)}
                </dd>
              </div>
            )}
            {sentiment.adjustedPositiveShare !== null && (
              <div className="flex flex-wrap justify-between gap-x-4">
                <dt>Positive after collapsing duplicates</dt>
                <dd className="font-semibold text-[var(--mopo-text-primary)]">
                  {pct(sentiment.adjustedPositiveShare)}
                </dd>
              </div>
            )}
          </dl>

          {sentiment.n < 300 && (
            <p className="text-xs text-[var(--mopo-accent)]">
              Small sample — treat this as directional only until n grows.
            </p>
          )}
        </div>
      )}
    </BuzzPanel>
  );
}
