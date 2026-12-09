"use client";

import { useQuery } from "@tanstack/react-query";
import { Wallet } from "lucide-react";
import Link from "next/link";
import { Card, CardHeader } from "@/components/ui/card";
import { EmptyState, ErrorState } from "@/components/ui/empty-state";
import { PageHeader } from "@/components/ui/page-header";
import { Skeleton } from "@/components/ui/skeleton";
import { api, describeError } from "@/lib/api";
import { useMe } from "@/lib/auth";
import { formatMoney, monthLabel } from "@/lib/format";
import { keys } from "@/lib/queries";
import type { FinanceSummary } from "@/lib/types";

export default function FinancePage() {
  const me = useMe();
  const org = me.organization.id;
  const summary = useQuery({
    queryKey: keys.finance(org),
    queryFn: ({ signal }) => api.get<FinanceSummary>("/api/finance/summary", undefined, signal),
  });

  return (
    <>
      <PageHeader title="Finance" description="Invoices and expenses, calculated from your records. Amounts are in the organization currency." />
      {summary.isPending ? (
        <div className="grid gap-4" aria-busy="true" aria-label="Loading finance overview">
          <div className="grid grid-cols-2 gap-4 lg:grid-cols-4">
            {Array.from({ length: 4 }, (_, index) => (
              <Skeleton key={index} className="h-24" />
            ))}
          </div>
          <Skeleton className="h-64" />
        </div>
      ) : summary.isError ? (
        <Card>
          <ErrorState message={describeError(summary.error)} onRetry={() => void summary.refetch()} />
        </Card>
      ) : (
        <FinanceBody data={summary.data} />
      )}
    </>
  );
}

function Kpi({ label, value, hint, tone }: { label: string; value: string; hint?: string; tone?: "warning" }) {
  return (
    <Card className="p-4">
      <p className="text-xs font-medium text-fg-subtle">{label}</p>
      <p className={`mt-2 text-xl font-semibold tracking-tight tabular-nums ${tone === "warning" ? "text-warning" : "text-fg"}`}>{value}</p>
      {hint ? <p className="mt-1 text-xs text-fg-subtle">{hint}</p> : null}
    </Card>
  );
}

function FinanceBody({ data }: { data: FinanceSummary }) {
  const money = (n: number) => formatMoney(n, data.currency, { compact: true });
  const nothing =
    data.outstandingCount === 0 && data.draftTotal === 0 && data.receivedThisMonth === 0 && data.spentThisMonth === 0 && data.months.every((m) => m.received === 0 && m.spent === 0);
  if (nothing) {
    return (
      <Card>
        <EmptyState
          icon={Wallet}
          title="No financial records yet"
          description="Create an invoice or record an expense and this overview fills in. Admins can also load clearly-marked example data from the Overview page."
          action={
            <Link href="/finance/invoices" className="inline-flex h-8 items-center rounded-md bg-accent px-3 text-[13px] font-medium text-accent-fg hover:bg-accent-hover">
              Go to invoices
            </Link>
          }
        />
      </Card>
    );
  }
  const max = Math.max(1, ...data.months.flatMap((m) => [m.received, m.spent]));
  return (
    <div className="grid gap-4">
      <div className="grid grid-cols-2 gap-4 lg:grid-cols-4">
        <Kpi label="Outstanding" value={money(data.outstanding)} hint={`${data.outstandingCount} sent, unpaid`} />
        <Kpi
          label="Overdue"
          value={money(data.overdue)}
          hint={`${data.overdueCount} past due date`}
          tone={data.overdueCount > 0 ? "warning" : undefined}
        />
        <Kpi label="Received this month" value={money(data.receivedThisMonth)} hint="Invoices marked paid" />
        <Kpi
          label="Net this month"
          value={money(data.netThisMonth)}
          hint={`${money(data.receivedThisMonth)} received − ${money(data.spentThisMonth)} spent`}
        />
      </div>
      <Card>
        <CardHeader title="Received vs. spent" description="Last 6 months: invoices by payment date, expenses by expense date" />
        <div className="flex h-52 items-end gap-3 px-4 pt-4 pb-3" role="img" aria-label="Received and spent by month">
          {data.months.map((point) => (
            <div key={point.month} className="flex h-full flex-1 flex-col items-center justify-end gap-1.5">
              <div className="flex h-full w-full items-end justify-center gap-1">
                <div
                  className="w-full max-w-6 rounded-sm bg-accent"
                  title={`Received ${formatMoney(point.received, data.currency, { exact: true })}`}
                  style={{ height: `${Math.max(point.received > 0 ? 3 : 1, (point.received / max) * 100)}%`, opacity: point.received > 0 ? 1 : 0.25 }}
                />
                <div
                  className="w-full max-w-6 rounded-sm bg-fg-subtle"
                  title={`Spent ${formatMoney(point.spent, data.currency, { exact: true })}`}
                  style={{ height: `${Math.max(point.spent > 0 ? 3 : 1, (point.spent / max) * 100)}%`, opacity: point.spent > 0 ? 0.8 : 0.25 }}
                />
              </div>
              <span className="text-[11px] text-fg-subtle">{monthLabel(point.month)}</span>
            </div>
          ))}
        </div>
        <div className="flex gap-4 border-t border-border px-4 py-2 text-xs text-fg-subtle">
          <span className="flex items-center gap-1.5">
            <span className="size-2 rounded-sm bg-accent" aria-hidden /> Received
          </span>
          <span className="flex items-center gap-1.5">
            <span className="size-2 rounded-sm bg-fg-subtle" aria-hidden /> Spent
          </span>
          {data.draftTotal > 0 ? <span className="ml-auto">Drafts not yet sent: {money(data.draftTotal)}</span> : null}
        </div>
      </Card>
    </div>
  );
}
