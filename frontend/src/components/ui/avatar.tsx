import { cn } from "@/lib/cn";
import { initials } from "@/lib/format";

export function Avatar({ name, size = "md", className }: { name: string; size?: "sm" | "md"; className?: string }) {
  return (
    <span
      aria-hidden
      className={cn(
        "inline-flex shrink-0 items-center justify-center rounded-full border border-border-strong bg-surface-2 font-medium text-fg-muted",
        size === "sm" ? "size-5 text-[9px]" : "size-7 text-[11px]",
        className,
      )}
    >
      {initials(name)}
    </span>
  );
}
