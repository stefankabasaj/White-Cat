"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { AlertTriangle, Building2, Info, LayoutDashboard } from "lucide-react";
import Link from "next/link";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardHeader } from "@/components/ui/card";
import { EmptyState, ErrorState } from "@/components/ui/empty-state";
import { PageHeader } from "@/components/ui/page-header";
import { Skeleton } from "@/components/ui/skeleton";
import { useToast } from "@/components/ui/toast";
import { api, describeError } from "@/lib/api";
import { useAuth, useMe } from "@/lib/auth";
import { actionLabel, formatMoney, formatPercent, formatRelative, monthLabel } from "@/lib/format";
import { keys, orgScope } from "@/lib/queries";
import type { DashboardSummary, DemoStatus } from "@/lib/types";

export default function DashboardPage() {
  const me = useMe();
  const { can } = useAuth();
  const org = me.organization.id;
  const summary = useQuery({
    queryKey: keys.dashboard(org),
    queryFn: ({ signal }) => api.get<DashboardSummary>("/api/dashboard/summary", undefined, signal),
  });
  const demo = useQuery({
    queryKey: keys.demo(org),
    queryFn: () => api.get<DemoStatus>("/api/demo-data"),
  });
  const toast = useToast();
  const queryClient = useQueryClient();

  const demoMutation = useMutation({
    mutationFn: (action: "load" | "remove") =>
      action === "load" ? api.post<DemoStatus>("/api/demo-data") : api.delete<DemoStatus>("/api/demo-data"),
    onSuccess: (_data, action) => {
      toast.success(action === "load" ? "Example data loaded" : "Example data removed");
      return queryClient.invalidateQueries({ queryKey: orgScope(org) });
    },
    onError: (error) => toast.error(describeError(error)),
  });

  const isAdmin = can("ADMIN");
  const demoLoaded = demo.data?.loaded ?? false;

  const actions = isAdmin ? (
    demoLoaded ? (
      <Button loading={demoMutation.isPending} onClick={() => demoMutation.mutate("remove")}>
        Remove example data
      </Button>
    ) : null
  ) : null;

  return (
    <>
      <PageHeader title="Overview" description={`${me.organization.name} · live from your CRM records`} actions={actions} />

      {demoLoaded ? (
        <div className="mb-6 flex items-start gap-2 rounded-md bg-warning-soft px-3 py-2 text-[13px] text-warning" role="note">
          <Info className="mt-0.5 size-4 shrink-0" aria-hidden />
          <span>This workspace contains fictional example records. Nothing here is real business data.</span>
        </div>
      ) : null}

      {summary.isPending ? (
        <DashboardSkeleton />
      ) : summary.isError ? (
        <Card>
          <ErrorState message={describeError(summary.error)} onRetry={() => void summary.refetch()} />
        </Card>
      ) : summary.data.empty ? (
        <Card>
          <EmptyState
            icon={LayoutDashboard}
            title="Nothing to show yet"
            description="The overview is calculated from your deals, companies and contacts. Add your first record, or load clearly-marked example data to explore."
            action={
              <>
                <Link
                  href="/crm/deals"
                  className="inline-flex h-8 items-center rounded-md bg-accent px-3 text-[13px] font-medium text-accent-fg hover:bg-accent-hover"
                >
                  Add a deal
                </Link>
                {isAdmin ? (
                  <Button loading={demoMutation.isPending} onClick={() => demoMutation.mutate("load")}>
                    Load example data
                  </Button>
                ) : null}
              </>
            }
          />
        </Card>
      ) : (
        <DashboardBody data={summary.data} />
      )}
    </>
  );
}

function DashboardSkeleton() {
  return (
    <div className="grid gap-4" aria-busy="true" aria-label="Loading overview">
      <div className="grid grid-cols-2 gap-4 lg:grid-cols-4">
        {Array.from({ length: 4 }, (_, index) => (
          <Skeleton key={index} className="h-24" />
        ))}
      </div>
      <div className="grid gap-4 lg:grid-cols-2">
        <Skeleton className="h-64" />
        <Skeleton className="h-64" />
      </div>
    </div>
  );
}

function Kpi({ label, value, hint }: { label: string; value: string; hint?: string }) {
  return (
    <Card className="p-4">
      <p className="text-xs font-medium text-fg-subtle">{label}</p>
      <p className="mt-2 text-xl font-semibold tracking-tight text-fg tabular-nums">{value}</p>
      {hint ? <p className="mt-1 text-xs text-fg-subtle">{hint}</p> : null}
    </Card>
  );
}

function DashboardBody({ data }: { data: DashboardSummary }) {
  const { currency, kpis, counts } = data;
  const money = (n: number) => formatMoney(n, currency, { compact: true });
  const maxRevenue = Math.max(1, ...data.revenueByMonth.map((m) => m.won));
  const maxPipeline = Math.max(1, ...data.pipeline.map((s) => s.amount));
  const delta = kpis.wonLastMonth > 0 ? (kpis.wonThisMonth - kpis.wonLastMonth) / kpis.wonLastMonth : null;

  return (
    <div className="grid gap-4">
      <div className="grid grid-cols-2 gap-4 lg:grid-cols-4">
        <Kpi label="Open pipeline" value={money(kpis.openPipelineValue)} hint={`${kpis.openDeals} open deals`} />
        <Kpi
          label="Won this month"
          value={money(kpis.wonThisMonth)}
          hint={delta === null ? "No won deals last month to compare" : `${delta >= 0 ? "+" : ""}${Math.round(delta * 100)}% vs last month`}
        />
        <Kpi label="Win rate (90d)" value={formatPercent(kpis.winRate90d)} hint="Won ÷ closed deals" />
        <Kpi
          label="Avg. won deal (90d)"
          value={kpis.averageWonDeal90d === null ? "—" : money(kpis.averageWonDeal90d)}
        />
      </div>

      <div className="grid gap-4 lg:grid-cols-2">
        <Card>
          <CardHeader title="Won revenue" description="Last 6 months, by close date" />
          <div className="flex h-48 items-end gap-3 px-4 pt-4 pb-3" role="img" aria-label="Won revenue by month">
            {data.revenueByMonth.map((point) => (
              <div key={point.month} className="flex h-full flex-1 flex-col items-center justify-end gap-1.5">
                <span className="text-[11px] text-fg-subtle tabular-nums">{point.won > 0 ? money(point.won) : ""}</span>
                <div
                  className="w-full rounded-sm bg-accent"
                  style={{ height: `${Math.max(point.won > 0 ? 3 : 1, (point.won / maxRevenue) * 100)}%`, opacity: point.won > 0 ? 1 : 0.25 }}
                />
                <span className="text-[11px] text-fg-subtle">{monthLabel(point.month)}</span>
              </div>
            ))}
          </div>
        </Card>

        <Card>
          <CardHeader title="Pipeline by stage" description="Open deal value" />
          <ul className="grid gap-3 px-4 py-4">
            {data.pipeline
              .filter((stage) => stage.kind === "OPEN")
              .map((stage) => (
                <li key={stage.stageId}>
                  <div className="mb-1 flex items-baseline justify-between text-[13px]">
                    <span className="text-fg">{stage.name}</span>
                    <span className="text-fg-subtle tabular-nums">
                      {money(stage.amount)} · {stage.deals}
                    </span>
                  </div>
                  <div className="h-1.5 overflow-hidden rounded-full bg-surface-3">
                    <div className="h-full rounded-full bg-accent" style={{ width: `${(stage.amount / maxPipeline) * 100}%` }} />
                  </div>
                </li>
              ))}
          </ul>
        </Card>
      </div>

      <div className="grid gap-4 lg:grid-cols-3">
        <Card className="lg:col-span-2">
          <CardHeader title="Needs attention" description="Computed from current records" />
          {data.signals.length === 0 ? (
            <p className="px-4 py-6 text-[13px] text-fg-subtle">Nothing needs attention right now.</p>
          ) : (
            <ul className="divide-y divide-border">
              {data.signals.map((signal) => (
                <li key={signal.id} className="flex items-start gap-3 px-4 py-3">
                  {signal.severity === "warning" ? (
                    <AlertTriangle className="mt-0.5 size-4 shrink-0 text-warning" aria-hidden />
                  ) : (
                    <Info className="mt-0.5 size-4 shrink-0 text-fg-subtle" aria-hidden />
                  )}
                  <div className="min-w-0 flex-1">
                    <p className="text-[13px] font-medium text-fg">{signal.title}</p>
                    <p className="text-xs text-fg-subtle">{signal.detail}</p>
                  </div>
                  <Badge tone={signal.severity === "warning" ? "warning" : "neutral"}>{signal.count}</Badge>
                </li>
              ))}
            </ul>
          )}
        </Card>

        <Card>
          <CardHeader title="Workspace" />
          <dl className="grid gap-2.5 px-4 py-4 text-[13px]">
            {[
              ["Clients", counts.clients],
              ["Prospects", counts.prospects],
              ["Contacts", counts.contacts],
              ["Active projects", counts.activeProjects],
              ["Open tasks", counts.openTasks],
              ["Members", counts.members],
              ["Pending invites", counts.pendingInvitations],
            ].map(([label, value]) => (
              <div key={label} className="flex items-center justify-between">
                <dt className="flex items-center gap-2 text-fg-muted">
                  {label === "Clients" ? <Building2 className="size-3.5" aria-hidden /> : null}
                  {label}
                </dt>
                <dd className="font-medium text-fg tabular-nums">{value}</dd>
              </div>
            ))}
          </dl>
        </Card>
      </div>

      <Card>
        <CardHeader title="Recent activity" />
        {data.recentActivity.length === 0 ? (
          <p className="px-4 py-6 text-[13px] text-fg-subtle">No activity yet.</p>
        ) : (
          <ul className="divide-y divide-border">
            {data.recentActivity.map((entry, index) => (
              <li key={`${entry.at}-${index}`} className="flex items-center justify-between gap-4 px-4 py-2.5 text-[13px]">
                <span className="min-w-0 truncate text-fg">
                  <span className="font-medium">{entry.actorName ?? "System"}</span>{" "}
                  <span className="text-fg-muted">{actionLabel(entry.action).toLowerCase()}</span>
                  {entry.summary ? <span className="text-fg-subtle"> · {entry.summary}</span> : null}
                </span>
                <time className="shrink-0 text-xs text-fg-subtle" dateTime={entry.at}>
                  {formatRelative(entry.at)}
                </time>
              </li>
            ))}
          </ul>
        )}
      </Card>
    </div>
  );
}
