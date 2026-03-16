import * as React from "react";
import { cn } from "@/lib/utils";
import { type LucideIcon } from "lucide-react";

interface StatCardProps {
  icon: LucideIcon;
  label: string;
  value: string | number;
  trend?: { value: number; label: string };
  iconColor?: string;
  className?: string;
}

export function StatCard({ icon: Icon, label, value, trend, iconColor = "var(--mopo-primary)", className }: StatCardProps) {
  return (
    <div
      className={cn(
        "rounded-[var(--radius-lg)] border border-white/8 bg-gradient-to-br from-white/6 to-white/2 p-6 text-center transition-all duration-300 hover:border-white/12 hover:shadow-md",
        className
      )}
    >
      <div
        className="mx-auto mb-4 flex h-14 w-14 items-center justify-center rounded-[var(--radius-md)]"
        style={{ backgroundColor: `color-mix(in srgb, ${iconColor} 20%, transparent)` }}
      >
        <Icon className="h-6 w-6" style={{ color: iconColor }} />
      </div>
      <div className="text-3xl font-extrabold tracking-tighter text-[var(--mopo-text-primary)]">
        {value}
      </div>
      <div className="mt-1 text-sm font-medium text-[var(--mopo-muted)]">{label}</div>
      {trend && (
        <div className={cn("mt-2 text-xs font-semibold", trend.value >= 0 ? "text-emerald-400" : "text-red-400")}>
          {trend.value >= 0 ? "+" : ""}{trend.value}% {trend.label}
        </div>
      )}
    </div>
  );
}
