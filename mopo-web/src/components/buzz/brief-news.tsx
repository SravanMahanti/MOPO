"use client";

/** Daily brief card and GDELT news strip. Sources are labelled, never merged. */

import { ExternalLink, Newspaper } from "lucide-react";
import type { DailyBrief, NewsItem } from "@/lib/buzz-api";
import { BuzzPanel, PanelEmpty, fmtWhen } from "./buzz-ui";

export function DailyBriefCard({ brief }: { brief: DailyBrief | null }) {
  const when = fmtWhen(brief?.generatedAt ?? null);
  return (
    <BuzzPanel
      title="Daily brief"
      subtitle={
        brief?.date
          ? `For ${brief.date}${when ? ` · generated ${when}` : ""}. Written over the numbers above — check n and CI before acting.`
          : "One-page summary of the day's talk, written over the measured numbers."
      }
    >
      {!brief ? (
        <PanelEmpty
          title="No brief yet"
          detail="The first brief is generated after enough comments have been classified to say something honest."
        />
      ) : (
        <div className="space-y-3">
          {brief.verdict && (
            <p className="break-words text-base font-bold text-[var(--mopo-text-primary)]">
              {brief.verdict}
            </p>
          )}
          {brief.body &&
            brief.body
              .split(/\n{2,}/)
              .map((para, i) => (
                <p
                  key={i}
                  className="whitespace-pre-line break-words text-sm leading-relaxed text-[var(--mopo-text-secondary)]"
                >
                  {para}
                </p>
              ))}
        </div>
      )}
    </BuzzPanel>
  );
}

export function NewsStrip({ news }: { news: NewsItem[] }) {
  return (
    <BuzzPanel
      title="News mentions"
      subtitle="Headlines via GDELT, linked to the publisher. Separate from YouTube comment sentiment."
    >
      {news.length === 0 ? (
        <PanelEmpty
          title="No news mentions found"
          detail="GDELT has no recent headlines for this film yet, or the news source is temporarily unavailable."
        />
      ) : (
        <ul className="divide-y divide-[var(--mopo-border)]">
          {news.map((n, i) => {
            const when = fmtWhen(n.publishedAt);
            return (
              <li key={`${n.url}-${i}`} className="py-2.5">
                <a
                  href={n.url}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="group flex min-w-0 items-start gap-2 text-sm"
                >
                  <Newspaper
                    className="mt-0.5 h-4 w-4 shrink-0 text-[var(--mopo-accent)]"
                    aria-hidden
                  />
                  <span className="min-w-0">
                    <span className="break-words font-semibold text-[var(--mopo-text-primary)] group-hover:underline">
                      {n.title}
                    </span>
                    <span className="mt-0.5 flex flex-wrap items-center gap-x-2 text-xs text-[var(--mopo-text-secondary)]">
                      {n.domain && <span>{n.domain}</span>}
                      {when && <span>{when}</span>}
                      <ExternalLink className="h-3 w-3" aria-hidden />
                    </span>
                  </span>
                </a>
              </li>
            );
          })}
        </ul>
      )}
    </BuzzPanel>
  );
}
