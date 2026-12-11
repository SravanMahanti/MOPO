"use client";

/** Shared chrome for buzz panels: consistent card, honest empty/error states. */

import type { ReactNode } from "react";
import { AlertTriangle, Inbox, Loader2, RefreshCw } from "lucide-react";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { cn } from "@/lib/utils";

export type PanelState<T> =
  | { status: "loading" }
  | { status: "error"; message: string }
  | { status: "ready"; data: T };

export const pct = (share: number | null, digits = 0): string =>
  share === null ? "—" : `${(share * 100).toFixed(digits)}%`;

export const fmtCount = (n: number): string =>
  n >= 1_000_000
    ? `${(n / 1_000_000).toFixed(1)}M`
    : n >= 1_000
      ? `${(n / 1_000).toFixed(1)}k`
      : String(Math.round(n));

export function fmtWhen(iso: string | null): string | null {
  if (!iso) return null;
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return d.toLocaleString(undefined, {
    month: "short",
    day: "numeric",
    hour: "numeric",
    minute: "2-digit",
  });
}

export function BuzzPanel({
  title,
  subtitle,
  children,
  className,
}: {
  title: string;
  subtitle?: string;
  children: ReactNode;
  className?: string;
}) {
  return (
    <Card className={cn("min-w-0 hover:translate-y-0", className)}>
      <CardHeader className="p-4 pb-2 sm:p-5 sm:pb-2">
        <CardTitle className="text-base">{title}</CardTitle>
        {subtitle && (
          <p className="text-xs text-[var(--mopo-text-secondary)]">{subtitle}</p>
        )}
      </CardHeader>
      <CardContent className="p-4 pt-2 sm:p-5 sm:pt-2">{children}</CardContent>
    </Card>
  );
}

export function PanelLoading({ label = "Loading…" }: { label?: string }) {
  return (
    <div className="flex items-center gap-2 py-8 text-sm text-[var(--mopo-text-secondary)]">
      <Loader2 className="h-4 w-4 animate-spin" aria-hidden />
      {label}
    </div>
  );
}

export function PanelEmpty({ title, detail }: { title: string; detail?: string }) {
  return (
    <div className="flex flex-col items-start gap-1 py-6">
      <span className="flex items-center gap-2 text-sm font-semibold text-[var(--mopo-text-primary)]">
        <Inbox className="h-4 w-4 text-[var(--mopo-accent)]" aria-hidden />
        {title}
      </span>
      {detail && <p className="text-sm text-[var(--mopo-text-secondary)]">{detail}</p>}
    </div>
  );
}

export function PanelError({
  message,
  onRetry,
}: {
  message: string;
  onRetry?: () => void;
}) {
  return (
    <div className="flex flex-col items-start gap-2 py-6" role="alert">
      <span className="flex items-center gap-2 text-sm font-semibold text-red-400">
        <AlertTriangle className="h-4 w-4" aria-hidden />
        Couldn&apos;t load this panel
      </span>
      <p className="break-words text-sm text-[var(--mopo-text-secondary)]">{message}</p>
      {onRetry && (
        <Button variant="outline" size="sm" onClick={onRetry}>
          <RefreshCw className="h-3.5 w-3.5" aria-hidden /> Retry
        </Button>
      )}
    </div>
  );
}

/** Render a panel body from its async state; `children` only sees real data. */
export function PanelBody<T>({
  state,
  onRetry,
  children,
}: {
  state: PanelState<T>;
  onRetry?: () => void;
  children: (data: T) => ReactNode;
}) {
  if (state.status === "loading") return <PanelLoading />;
  if (state.status === "error") return <PanelError message={state.message} onRetry={onRetry} />;
  return <>{children(state.data)}</>;
}
