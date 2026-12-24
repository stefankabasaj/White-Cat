"use client";

import { useQuery } from "@tanstack/react-query";
import { Badge } from "@/components/ui/badge";
import { Card, CardHeader } from "@/components/ui/card";
import { ErrorState } from "@/components/ui/empty-state";
import { Skeleton } from "@/components/ui/skeleton";
import { api, describeError } from "@/lib/api";
import { useMe } from "@/lib/auth";
import { formatDate } from "@/lib/format";
import { keys } from "@/lib/queries";
import type { Subscription } from "@/lib/types";

export function BillingTab() {
  const org = useMe().organization.id;
  const query = useQuery({ queryKey: keys.subscription(org), queryFn: () => api.get<Subscription>("/api/billing/subscription") });

  if (query.isPending) return <Skeleton className="h-48" />;
  if (query.isError) {
    return (
      <Card>
        <ErrorState message={describeError(query.error)} onRetry={() => void query.refetch()} />
      </Card>
    );
  }
  const sub = query.data;
  const used = sub.members + sub.pendingInvitations;
  const ratio = Math.min(1, used / Math.max(1, sub.seatLimit));

  return (
    <Card>
      <CardHeader title="Plan & billing" />
      <div className="grid gap-5 p-4">
        <div className="flex items-center gap-2">
          <span className="text-base font-semibold text-fg">{sub.planLabel}</span>
          <Badge tone={sub.status === "ACTIVE" ? "success" : "warning"}>{sub.status.toLowerCase().replace("_", " ")}</Badge>
        </div>
        <div>
          <div className="mb-1.5 flex items-baseline justify-between text-[13px]">
            <span className="text-fg-muted">Seats</span>
            <span className="text-fg tabular-nums">
              {used} of {sub.seatLimit} used
            </span>
          </div>
          <div className="h-1.5 overflow-hidden rounded-full bg-surface-3" role="meter" aria-valuenow={Math.min(used, sub.seatLimit)} aria-valuemin={0} aria-valuemax={sub.seatLimit} aria-valuetext={`${used} of ${sub.seatLimit} seats used`} aria-label="Seats used">
            <div className={ratio >= 1 ? "h-full bg-danger" : "h-full bg-accent"} style={{ width: `${ratio * 100}%` }} />
          </div>
          <p className="mt-1.5 text-xs text-fg-subtle">
            {sub.members} members + {sub.pendingInvitations} pending invitations
          </p>
        </div>
        {sub.currentPeriodEnd ? <p className="text-xs text-fg-subtle">Current period ends {formatDate(sub.currentPeriodEnd)}.</p> : null}
        <p className="rounded-md bg-surface-2 px-3 py-2 text-xs text-fg-muted">
          Seat limits apply to members and pending invitations. Online payments and plan changes are not available yet.
        </p>
      </div>
    </Card>
  );
}
