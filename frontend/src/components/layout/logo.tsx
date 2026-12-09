import { cn } from "@/lib/cn";

/** Simple geometric mark + wordmark. Uses currentColor so it works in both themes. */
export function Logo({ className, showWordmark = true }: { className?: string; showWordmark?: boolean }) {
  return (
    <span className={cn("inline-flex items-center gap-2 text-fg", className)}>
      <svg width="22" height="22" viewBox="0 0 24 24" fill="none" aria-hidden>
        <rect x="1.5" y="1.5" width="21" height="21" rx="5" stroke="currentColor" strokeWidth="1.5" />
        <path d="M6.5 9.2 8.4 5.8l2.4 2.2h2.4l2.4-2.2 1.9 3.4v5.2a5.5 5.5 0 0 1-11 0V9.2Z" fill="var(--accent)" />
        <circle cx="9.6" cy="12.2" r="0.9" fill="var(--bg)" />
        <circle cx="14.4" cy="12.2" r="0.9" fill="var(--bg)" />
      </svg>
      {showWordmark ? <span className="text-sm font-semibold tracking-tight">White Cat OS</span> : null}
    </span>
  );
}
