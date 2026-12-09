import type { LucideIcon } from "lucide-react";
import { AlertCircle } from "lucide-react";
import type { ReactNode } from "react";
import { cn } from "@/lib/cn";
import { Button } from "./button";

export function EmptyState({
  icon: Icon,
  title,
  description,
  action,
  className,
}: {
  icon?: LucideIcon;
  title: string;
  description?: string;
  action?: ReactNode;
  className?: string;
}) {
  return (
    <div className={cn("flex flex-col items-center justify-center px-6 py-14 text-center", className)}>
      {Icon ? (
        <div className="mb-3 flex size-9 items-center justify-center rounded-md border border-border bg-surface text-fg-subtle">
          <Icon className="size-4" aria-hidden />
        </div>
      ) : null}
      <h3 className="text-sm font-medium text-fg">{title}</h3>
      {description ? <p className="mt-1 max-w-sm text-[13px] text-fg-subtle">{description}</p> : null}
      {action ? <div className="mt-4 flex items-center gap-2">{action}</div> : null}
    </div>
  );
}

export function ErrorState({
  message,
  onRetry,
  className,
}: {
  message: string;
  onRetry?: () => void;
  className?: string;
}) {
  return (
    <div role="alert" className={cn("flex flex-col items-center justify-center px-6 py-12 text-center", className)}>
      <div className="mb-3 flex size-9 items-center justify-center rounded-md bg-danger-soft text-danger">
        <AlertCircle className="size-4" aria-hidden />
      </div>
      <h3 className="text-sm font-medium text-fg">Couldn&apos;t load this</h3>
      <p className="mt-1 max-w-sm text-[13px] text-fg-subtle">{message}</p>
      {onRetry ? (
        <Button className="mt-4" size="sm" onClick={onRetry}>
          Try again
        </Button>
      ) : null}
    </div>
  );
}
