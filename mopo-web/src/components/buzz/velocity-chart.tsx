"use client";

/**
 * Buzz velocity as a dependency-free responsive SVG line/area chart.
 * Plots views/hour when the backend reports it, else mention volume —
 * and says which one it is plotting.
 */

import type { VelocityPoint } from "@/lib/buzz-api";
import { BuzzPanel, PanelEmpty, fmtCount } from "./buzz-ui";

const W = 640;
const H = 180;
const PAD = { top: 14, right: 10, bottom: 22, left: 10 };

function fmtDay(iso: string): string {
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return d.toLocaleDateString(undefined, { month: "short", day: "numeric" });
}

export function VelocityChart({ velocity }: { velocity: VelocityPoint[] }) {
  const useViews = velocity.some((p) => p.viewsPerHour !== null);
  const series = velocity
    .map((p) => ({ at: p.at, value: useViews ? p.viewsPerHour : p.mentions }))
    .filter((p): p is { at: string; value: number } => p.value !== null);
  const unit = useViews ? "views/hour across tracked videos" : "mentions per bucket";

  return (
    <BuzzPanel title="Buzz velocity" subtitle={`YouTube ${unit}.`}>
      {series.length === 0 ? (
        <PanelEmpty
          title="No velocity data yet"
          detail="Velocity needs repeated snapshots over time — it cannot be backfilled. It appears after ingests have run at least twice."
        />
      ) : series.length === 1 ? (
        <div className="py-4">
          <p className="text-3xl font-extrabold text-[var(--mopo-text-primary)]">
            {fmtCount(series[0].value)}
            <span className="ml-2 text-sm font-normal text-[var(--mopo-text-secondary)]">
              {unit} · {fmtDay(series[0].at)}
            </span>
          </p>
          <p className="mt-2 text-sm text-[var(--mopo-text-secondary)]">
            Only one snapshot so far — the trend line appears after the next ingest.
          </p>
        </div>
      ) : (
        <VelocitySvg series={series} unit={unit} />
      )}
    </BuzzPanel>
  );
}

function VelocitySvg({
  series,
  unit,
}: {
  series: Array<{ at: string; value: number }>;
  unit: string;
}) {
  const max = Math.max(...series.map((p) => p.value), 1);
  const min = Math.min(...series.map((p) => p.value), 0);
  const span = max - min || 1;
  const innerW = W - PAD.left - PAD.right;
  const innerH = H - PAD.top - PAD.bottom;
  const x = (i: number) => PAD.left + (i / (series.length - 1)) * innerW;
  const y = (v: number) => PAD.top + (1 - (v - min) / span) * innerH;
  const line = series.map((p, i) => `${x(i)},${y(p.value)}`).join(" ");
  const area = `${PAD.left},${H - PAD.bottom} ${line} ${PAD.left + innerW},${H - PAD.bottom}`;
  const last = series[series.length - 1];
  const peak = series.reduce((a, b) => (b.value > a.value ? b : a), series[0]);

  return (
    <div className="min-w-0">
      <div className="flex flex-wrap items-baseline gap-x-4 gap-y-1 text-sm">
        <span className="text-2xl font-extrabold text-[var(--mopo-text-primary)]">
          {fmtCount(last.value)}
        </span>
        <span className="text-[var(--mopo-text-secondary)]">
          latest · peak {fmtCount(peak.value)} on {fmtDay(peak.at)}
        </span>
      </div>
      <svg
        viewBox={`0 0 ${W} ${H}`}
        className="mt-2 h-auto w-full"
        role="img"
        aria-label={`Velocity trend, ${unit}. Latest ${fmtCount(last.value)}, peak ${fmtCount(peak.value)}.`}
        preserveAspectRatio="none"
      >
        <polygon points={area} fill="rgba(229,9,20,0.15)" />
        <polyline
          points={line}
          fill="none"
          stroke="#E50914"
          strokeWidth="2.5"
          strokeLinejoin="round"
          strokeLinecap="round"
          vectorEffect="non-scaling-stroke"
        />
        <circle cx={x(series.length - 1)} cy={y(last.value)} r="4" fill="#E8B84B" />
        <text x={PAD.left} y={H - 6} fill="var(--mopo-text-secondary)" fontSize="12">
          {fmtDay(series[0].at)}
        </text>
        <text
          x={W - PAD.right}
          y={H - 6}
          textAnchor="end"
          fill="var(--mopo-text-secondary)"
          fontSize="12"
        >
          {fmtDay(last.at)}
        </text>
        <text x={PAD.left} y={12} fill="var(--mopo-text-secondary)" fontSize="12">
          peak {fmtCount(max)}
        </text>
      </svg>
    </div>
  );
}
