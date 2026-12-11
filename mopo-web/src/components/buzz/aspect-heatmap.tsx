"use client";

/**
 * Aspect heatmap as mobile-safe rows (no wide table): each aspect gets a
 * segmented positive/negative bar, a net-sentiment heat chip, and its
 * mention count. Aspects with no mentions say so instead of showing 0%.
 */

import type { AspectScore } from "@/lib/buzz-api";
import { BuzzPanel, PanelEmpty, fmtCount, pct } from "./buzz-ui";

const EXPECTED = [
  "BGM / music",
  "Comedy",
  "Runtime",
  "Story",
  "Acting",
  "VFX",
  "Direction",
  "Ticket pricing",
];

function heatStyle(net: number): React.CSSProperties {
  // net in -1..1 → red (negative) through neutral to green (positive).
  const intensity = Math.min(1, Math.abs(net));
  const rgb = net >= 0 ? "34,197,94" : "229,9,20";
  return {
    backgroundColor: `rgba(${rgb},${0.12 + intensity * 0.35})`,
    color: net >= 0 ? "#4ade80" : "#f87171",
    border: `1px solid rgba(${rgb},0.45)`,
  };
}

export function AspectHeatmap({ aspects }: { aspects: AspectScore[] }) {
  const byLabel = new Map(aspects.map((a) => [a.label.toLowerCase(), a]));
  const ordered: AspectScore[] = [
    ...EXPECTED.map(
      (label) =>
        byLabel.get(label.toLowerCase()) ?? {
          key: label.toLowerCase(),
          label,
          positiveShare: null,
          negativeShare: null,
          mentions: 0,
        }
    ),
    ...aspects.filter((a) => !EXPECTED.some((e) => e.toLowerCase() === a.label.toLowerCase())),
  ];
  const anyData = aspects.some((a) => a.mentions > 0);

  return (
    <BuzzPanel
      title="What people praise or pan"
      subtitle="Aspect sentiment from classified comments. Net = positive minus negative share."
    >
      {!anyData ? (
        <PanelEmpty
          title="No aspect data yet"
          detail="Once comments are classified, BGM, comedy, runtime, story, acting, VFX, direction and ticket pricing show up here."
        />
      ) : (
        <ul className="space-y-3">
          {ordered.map((a) => {
            const net =
              a.positiveShare !== null && a.negativeShare !== null
                ? a.positiveShare - a.negativeShare
                : null;
            return (
              <li key={a.key} className="min-w-0">
                <div className="flex flex-wrap items-center gap-x-2 gap-y-1 text-sm">
                  <span className="w-28 shrink-0 font-semibold text-[var(--mopo-text-primary)]">
                    {a.label}
                  </span>
                  {a.mentions === 0 || net === null ? (
                    <span className="text-[var(--mopo-text-secondary)]">no mentions yet</span>
                  ) : (
                    <>
                      <span
                        className="rounded-full px-2 py-0.5 text-xs font-bold"
                        style={heatStyle(net)}
                      >
                        {net >= 0 ? "+" : ""}
                        {Math.round(net * 100)}
                      </span>
                      <span className="text-[var(--mopo-text-secondary)]">
                        {pct(a.positiveShare)} pos · {pct(a.negativeShare)} neg ·{" "}
                        {fmtCount(a.mentions)} mentions
                      </span>
                    </>
                  )}
                </div>
                {a.mentions > 0 && (
                  <div className="mt-1 flex h-2 w-full overflow-hidden rounded-full bg-white/5" aria-hidden>
                    <div
                      className="h-full shrink-0 bg-green-500"
                      style={{ width: `${(a.positiveShare ?? 0) * 100}%` }}
                    />
                    <div
                      className="h-full shrink-0 bg-[#E50914]"
                      style={{ width: `${(a.negativeShare ?? 0) * 100}%` }}
                    />
                  </div>
                )}
              </li>
            );
          })}
        </ul>
      )}
    </BuzzPanel>
  );
}
