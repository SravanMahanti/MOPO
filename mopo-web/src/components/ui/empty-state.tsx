import * as React from "react";
import { cn } from "@/lib/utils";
import { type LucideIcon } from "lucide-react";
import { Button } from "./button";

interface EmptyStateProps {
  icon: LucideIcon;
  title: string;
  description?: string;
  action?: { label: string; onClick: () => void };
  className?: string;
}

export function EmptyState({ icon: Icon, title, description, action, className }: EmptyStateProps) {
  return (
    <div
      className={cn(
        "flex flex-col items-center justify-center py-16 text-center border border-dashed border-[var(--mopo-border)] rounded-[var(--radius-xl)] bg-white/2",
        className
      )}
    >
      <Icon className="h-16 w-16 text-[var(--mopo-muted)] opacity-30 mb-4" />
      <h3 className="text-lg font-bold text-[var(--mopo-text-primary)]">{title}</h3>
      {description && (
        <p className="mt-2 max-w-md text-sm text-[var(--mopo-text-secondary)]">{description}</p>
      )}
      {action && (
        <Button onClick={action.onClick} className="mt-6">
          {action.label}
        </Button>
      )}
    </div>
  );
}
