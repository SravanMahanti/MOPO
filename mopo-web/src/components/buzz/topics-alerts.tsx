"use client";

/** Topic clusters and threshold alerts — each with its own honest empty state. */

import { AlertOctagon, AlertTriangle, Info, TrendingDown, TrendingUp, Minus } from "lucide-react";
import type { BuzzAlert, BuzzTopic } from "@/lib/buzz-api";
import { BuzzPanel, PanelEmpty, fmtCount, fmtWhen } from "./buzz-ui";

export function TopicsList({ topics }: { topics: BuzzTopic[] }) {
  const sorted = [...topics].sort((a, b) => b.mentions - a.mentions);
  return (
    <BuzzPanel
      title="What people are talking about"
      subtitle="Topic clusters from classified comments, biggest first."
    >
      {sorted.length === 0 ? (
        <PanelEmpty
          title="No topics yet"
          detail="Topics emerge from classified comments after an ingest — nothing is shown until there is real talk to cluster."
        />
      ) : (
        <ul className="divide-y divide-[var(--mopo-border)]">
          {sorted.map((t) => (
            <li key={t.label} className="flex min-w-0 items-center gap-2 py-2.5 text-sm">
              <span className="min-w-0 flex-1 break-words font-semibold text-[var(--mopo-text-primary)]">
                {t.label}
              </span>
              {t.netSentiment !== null && (
                <span
                  className={
                    t.netSentiment >= 0.1
                      ? "shrink-0 text-green-400"
                      : t.netSentiment <= -0.1
                        ? "shrink-0 text-red-400"
                        : "shrink-0 text-[var(--mopo-text-secondary)]"
                  }
                >
                  {t.netSentiment >= 0 ? "+" : ""}
                  {Math.round(t.netSentiment * 100)}
                </span>
              )}
              {t.trend === "rising" && (
                <TrendingUp className="h-4 w-4 shrink-0 text-[var(--mopo-accent)]" aria-label="rising" />
              )}
              {t.trend === "falling" && (
                <TrendingDown className="h-4 w-4 shrink-0 text-[var(--mopo-text-secondary)]" aria-label="falling" />
              )}
              {t.trend === "steady" && (
                <Minus className="h-4 w-4 shrink-0 text-[var(--mopo-text-secondary)]" aria-label="steady" />
              )}
              <span className="shrink-0 text-[var(--mopo-text-secondary)]">
                {fmtCount(t.mentions)} mentions
              </span>
            </li>
          ))}
        </ul>
      )}
    </BuzzPanel>
  );
}

const SEVERITY = {
  critical: { icon: AlertOctagon, className: "text-red-400" },
  warning: { icon: AlertTriangle, className: "text-[var(--mopo-accent)]" },
  info: { icon: Info, className: "text-[var(--mopo-text-secondary)]" },
} as const;

export function AlertsList({ alerts }: { alerts: BuzzAlert[] }) {
  return (
    <BuzzPanel title="Alerts" subtitle="Threshold crossings with their cause — sentiment drops, spoiler spikes, coordinated-looking bursts.">
      {alerts.length === 0 ? (
        <PanelEmpty
          title="No alerts"
          detail="Nothing has crossed an alert threshold for this film. Alerts appear here when sentiment, spoilers or duplication move sharply."
        />
      ) : (
        <ul className="space-y-3">
          {alerts.map((a) => {
            const { icon: Icon, className } = SEVERITY[a.severity];
            const when = fmtWhen(a.createdAt);
            return (
              <li key={a.id} className="flex min-w-0 gap-2.5 text-sm">
                <Icon className={`mt-0.5 h-4 w-4 shrink-0 ${className}`} aria-hidden />
                <div className="min-w-0">
                  <p className="break-words font-semibold text-[var(--mopo-text-primary)]">
                    {a.title}
                    {when && (
                      <span className="ml-2 text-xs font-normal text-[var(--mopo-text-secondary)]">
                        {when}
                      </span>
                    )}
                  </p>
                  {a.detail && (
                    <p className="break-words text-[var(--mopo-text-secondary)]">{a.detail}</p>
                  )}
                </div>
              </li>
            );
          })}
        </ul>
      )}
    </BuzzPanel>
  );
}
