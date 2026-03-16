import * as React from "react";
import { cn } from "@/lib/utils";

const Input = React.forwardRef<HTMLInputElement, React.InputHTMLAttributes<HTMLInputElement>>(
  ({ className, type, ...props }, ref) => {
    return (
      <input
        type={type}
        className={cn(
          "flex h-10 w-full rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] px-4 py-2 text-sm text-[var(--mopo-text-primary)] placeholder:text-[var(--mopo-muted)] transition-colors focus:border-[var(--mopo-primary)] focus:outline-none focus:ring-2 focus:ring-[var(--mopo-primary)]/20 disabled:cursor-not-allowed disabled:opacity-50",
          className
        )}
        ref={ref}
        {...props}
      />
    );
  }
);
Input.displayName = "Input";

export { Input };
