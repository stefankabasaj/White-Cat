"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Handshake, LayoutGrid, List, Plus } from "lucide-react";
import { useState, type FormEvent } from "react";
import { Badge, ExampleBadge, type Tone } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { DataTable, type Column } from "@/components/ui/data-table";
import { ConfirmDialog, Sheet } from "@/components/ui/dialog";
import { EmptyState, ErrorState } from "@/components/ui/empty-state";
import { Field, Input, Select, Textarea } from "@/components/ui/field";
import { PageHeader } from "@/components/ui/page-header";
import { SearchInput } from "@/components/ui/search-input";
import { Skeleton } from "@/components/ui/skeleton";
import { useToast } from "@/components/ui/toast";
import { ApiError, api, describeError } from "@/lib/api";
import { useAuth, useMe } from "@/lib/auth";
import { cn } from "@/lib/cn";
import { useCompanyOptions } from "@/lib/crm-hooks";
import { formatDate, formatMoney, isOverdue } from "@/lib/format";
import { keys, orgScope } from "@/lib/queries";
import type { BoardColumn, Contact, Deal, DealInput, PageResponse, Stage, StageKind } from "@/lib/types";
import { useListState } from "@/lib/use-list-state";

const KIND_TONE: Record<StageKind, Tone> = { OPEN: "accent", WON: "success", LOST: "neutral" };

export default function DealsPage() {
  const me = useMe();
  const org = me.organization.id;
  const { can } = useAuth();
  const canWrite = can("MEMBER");
  const [view, setView] = useState<"board" | "list">("board");
  const [editing, setEditing] = useState<Deal | "new" | null>(null);
  const [deleting, setDeleting] = useState<Deal | null>(null);
  const toast = useToast();
  const queryClient = useQueryClient();

  const stages = useQuery({
    queryKey: keys.stages(org),
    queryFn: () => api.get<Stage[]>("/api/crm/pipeline/stages"),
  });

  const remove = useMutation({
    mutationFn: (id: string) => api.delete(`/api/crm/deals/${id}`),
    onSuccess: () => {
      toast.success("Deal deleted");
      return queryClient.invalidateQueries({ queryKey: orgScope(org) });
    },
    onError: (error) => toast.error(describeError(error)),
  });

  return (
    <>
      <PageHeader
        title="Deals"
        description="Track opportunities from first conversation to signed."
        actions={
          <>
            <div className="inline-flex rounded-md border border-border-strong p-0.5" role="group" aria-label="View">
              {(
                [
                  ["board", LayoutGrid, "Board"],
                  ["list", List, "List"],
                ] as const
              ).map(([id, Icon, text]) => (
                <button
                  key={id}
                  type="button"
                  aria-pressed={view === id}
                  onClick={() => setView(id)}
                  className={cn(
                    "inline-flex h-6 items-center gap-1.5 rounded-sm px-2 text-xs font-medium",
                    view === id ? "bg-surface-3 text-fg" : "text-fg-subtle hover:text-fg",
                  )}
                >
                  <Icon className="size-3.5" aria-hidden />
                  {text}
                </button>
              ))}
            </div>
            {canWrite ? (
              <Button variant="primary" icon={<Plus className="size-3.5" />} onClick={() => setEditing("new")}>
                New deal
              </Button>
            ) : null}
          </>
        }
      />

      {view === "board" ? (
        <Board canWrite={canWrite} currency={me.organization.currency} onOpen={setEditing} onCreate={() => setEditing("new")} />
      ) : (
        <DealList canWrite={canWrite} currency={me.organization.currency} stages={stages.data ?? []} onOpen={setEditing} onCreate={() => setEditing("new")} />
      )}

      <DealSheet
        key={editing === null ? "closed" : editing === "new" ? "new" : editing.id}
        deal={editing}
        stages={stages.data ?? []}
        canDelete={can("ADMIN")}
        onClose={() => setEditing(null)}
        onDelete={(d) => {
          setEditing(null);
          setDeleting(d);
        }}
      />
      <ConfirmDialog
        open={deleting !== null}
        onClose={() => setDeleting(null)}
        title="Delete deal?"
        description={`"${deleting?.title ?? ""}" will be permanently removed.`}
        confirmLabel="Delete"
        destructive
        onConfirm={async () => {
          if (deleting) await remove.mutateAsync(deleting.id).catch(() => undefined);
        }}
      />
    </>
  );
}

function Board({
  canWrite,
  currency,
  onOpen,
  onCreate,
}: {
  canWrite: boolean;
  currency: string;
  onOpen: (deal: Deal) => void;
  onCreate: () => void;
}) {
  const org = useMe().organization.id;
  const queryClient = useQueryClient();
  const toast = useToast();
  const [dragOver, setDragOver] = useState<string | null>(null);

  const board = useQuery({
    queryKey: keys.board(org),
    queryFn: ({ signal }) => api.get<BoardColumn[]>("/api/crm/deals/board", undefined, signal),
  });

  const move = useMutation({
    mutationFn: ({ dealId, stageId }: { dealId: string; stageId: string }) =>
      api.patch<Deal>(`/api/crm/deals/${dealId}/stage`, { stageId }),
    onMutate: async ({ dealId, stageId }) => {
      await queryClient.cancelQueries({ queryKey: keys.board(org) });
      const previous = queryClient.getQueryData<BoardColumn[]>(keys.board(org));
      if (previous) {
        const deal = previous.flatMap((c) => c.deals).find((d) => d.id === dealId);
        if (deal) {
          queryClient.setQueryData<BoardColumn[]>(
            keys.board(org),
            previous.map((column) => {
              const without = column.deals.filter((d) => d.id !== dealId);
              const deals = column.stage.id === stageId ? [{ ...deal, stageId }, ...without] : without;
              const delta = (column.stage.id === stageId ? deal.amount : 0) - (without.length !== column.deals.length ? deal.amount : 0);
              return { ...column, deals, dealCount: deals.length, totalAmount: column.totalAmount + delta };
            }),
          );
        }
      }
      return { previous };
    },
    onError: (error, _vars, context) => {
      if (context?.previous) queryClient.setQueryData(keys.board(org), context.previous);
      toast.error(describeError(error));
    },
    onSettled: () => queryClient.invalidateQueries({ queryKey: orgScope(org) }),
  });

  if (board.isPending) {
    return (
      <div className="flex gap-3 overflow-x-auto" aria-busy="true" aria-label="Loading board">
        {Array.from({ length: 4 }, (_, index) => (
          <Skeleton key={index} className="h-64 w-72 shrink-0" />
        ))}
      </div>
    );
  }
  if (board.isError) {
    return (
      <div className="rounded-lg border border-border">
        <ErrorState message={describeError(board.error)} onRetry={() => void board.refetch()} />
      </div>
    );
  }

  const totalDeals = board.data.reduce((sum, column) => sum + column.dealCount, 0);
  if (totalDeals === 0) {
    return (
      <div className="rounded-lg border border-border">
        <EmptyState
          icon={Handshake}
          title="No deals yet"
          description="Create your first deal, then drag it across the pipeline as it progresses."
          action={canWrite ? <Button variant="primary" onClick={onCreate}>New deal</Button> : null}
        />
      </div>
    );
  }

  return (
    <div className="-mx-4 flex gap-3 overflow-x-auto px-4 pb-4 md:mx-0 md:px-0">
      {board.data.map((column) => (
        <section
          key={column.stage.id}
          aria-label={column.stage.name}
          onDragOver={canWrite ? (e) => { e.preventDefault(); setDragOver(column.stage.id); } : undefined}
          onDragLeave={() => setDragOver((current) => (current === column.stage.id ? null : current))}
          onDrop={
            canWrite
              ? (e) => {
                  e.preventDefault();
                  setDragOver(null);
                  const dealId = e.dataTransfer.getData("text/plain");
                  const origin = board.data.find((c) => c.deals.some((d) => d.id === dealId));
                  if (dealId && origin && origin.stage.id !== column.stage.id) {
                    move.mutate({ dealId, stageId: column.stage.id });
                  }
                }
              : undefined
          }
          className={cn(
            "flex max-h-[calc(100dvh-14rem)] w-72 shrink-0 flex-col rounded-lg border bg-surface",
            dragOver === column.stage.id ? "border-accent" : "border-border",
          )}
        >
          <header className="flex items-center justify-between gap-2 border-b border-border px-3 py-2.5">
            <div className="flex min-w-0 items-center gap-2">
              <h2 className="truncate text-[13px] font-medium text-fg">{column.stage.name}</h2>
              <Badge tone={KIND_TONE[column.stage.kind]}>{column.dealCount}</Badge>
            </div>
            <span className="text-xs text-fg-subtle tabular-nums">{formatMoney(column.totalAmount, currency, { compact: true })}</span>
          </header>
          <ul className="flex-1 space-y-2 overflow-y-auto p-2">
            {column.deals.length === 0 ? <li className="px-2 py-6 text-center text-xs text-fg-subtle">No deals</li> : null}
            {column.deals.map((deal) => (
              <li key={deal.id}>
                <button
                  type="button"
                  draggable={canWrite}
                  onDragStart={(e) => e.dataTransfer.setData("text/plain", deal.id)}
                  onClick={() => onOpen(deal)}
                  className="w-full rounded-md border border-border bg-bg p-3 text-left hover:border-border-strong"
                >
                  <span className="flex items-start justify-between gap-2">
                    <span className="text-[13px] font-medium text-fg">{deal.title}</span>
                    {deal.demo ? <ExampleBadge /> : null}
                  </span>
                  <span className="mt-0.5 block truncate text-xs text-fg-subtle">{deal.companyName ?? "No company"}</span>
                  <span className="mt-2 flex items-center justify-between text-xs">
                    <span className="font-medium text-fg tabular-nums">{formatMoney(deal.amount, currency)}</span>
                    {deal.expectedCloseDate ? (
                      <span className={cn(deal.stageKind === "OPEN" && isOverdue(deal.expectedCloseDate) ? "text-danger" : "text-fg-subtle")}>
                        {formatDate(deal.expectedCloseDate)}
                      </span>
                    ) : null}
                  </span>
                </button>
              </li>
            ))}
          </ul>
        </section>
      ))}
    </div>
  );
}

function DealList({
  canWrite,
  currency,
  stages,
  onOpen,
  onCreate,
}: {
  canWrite: boolean;
  currency: string;
  stages: Stage[];
  onOpen: (deal: Deal) => void;
  onCreate: () => void;
}) {
  const org = useMe().organization.id;
  const list = useListState({ key: "updatedAt", dir: "desc" });
  const params = { q: list.q, status: list.filter, page: list.page, size: list.size, sort: list.sort.key, dir: list.sort.dir };
  const query = useQuery({
    queryKey: keys.deals(org, params),
    queryFn: ({ signal }) => api.get<PageResponse<Deal>>("/api/crm/deals", params, signal),
    placeholderData: (previous) => previous,
  });
  void stages;

  const columns: Column<Deal>[] = [
    {
      key: "title",
      header: "Deal",
      sortKey: "title",
      render: (d) => (
        <span className="flex items-center gap-2">
          <span className="font-medium text-fg">{d.title}</span>
          {d.demo ? <ExampleBadge /> : null}
        </span>
      ),
    },
    { key: "company", header: "Company", render: (d) => <span className="text-fg-muted">{d.companyName ?? "—"}</span> },
    { key: "stage", header: "Stage", render: (d) => <Badge tone={d.stageKind ? KIND_TONE[d.stageKind] : "neutral"}>{d.stageName ?? "—"}</Badge> },
    { key: "amount", header: "Amount", sortKey: "amount", className: "text-right tabular-nums", render: (d) => formatMoney(d.amount, currency) },
    {
      key: "expectedCloseDate",
      header: "Expected close",
      sortKey: "expectedCloseDate",
      render: (d) => (
        <span className={cn(d.stageKind === "OPEN" && isOverdue(d.expectedCloseDate) ? "text-danger" : "text-fg-subtle")}>
          {formatDate(d.expectedCloseDate)}
        </span>
      ),
    },
  ];
  const filtered = Boolean(list.q || list.filter);

  return (
    <>
      <div className="mb-3 flex flex-wrap items-center gap-2">
        <SearchInput className="w-full sm:w-64" value={list.q} onChange={list.setQ} placeholder="Search deals" />
        <Select className="w-36" value={list.filter} onChange={(e) => list.setFilter(e.target.value)} aria-label="Filter by status">
          <option value="">All statuses</option>
          <option value="OPEN">Open</option>
          <option value="WON">Won</option>
          <option value="LOST">Lost</option>
        </Select>
      </div>
      <DataTable
        columns={columns}
        rows={query.data?.items}
        rowKey={(d) => d.id}
        loading={query.isFetching}
        error={query.error}
        onRetry={() => void query.refetch()}
        sort={list.sort}
        onSort={list.toggleSort}
        onRowClick={onOpen}
        empty={
          <EmptyState
            icon={Handshake}
            title={filtered ? "No deals match your filters" : "No deals yet"}
            description={filtered ? "Try a different search or status." : "Create your first deal to start tracking revenue."}
            action={!filtered && canWrite ? <Button variant="primary" onClick={onCreate}>New deal</Button> : null}
          />
        }
        pagination={
          query.data
            ? { page: query.data.page, size: query.data.size, totalItems: query.data.totalItems, totalPages: query.data.totalPages, onChange: list.setPage }
            : undefined
        }
      />
    </>
  );
}

function DealSheet({
  deal,
  stages,
  canDelete,
  onClose,
  onDelete,
}: {
  deal: Deal | "new" | null;
  stages: Stage[];
  canDelete: boolean;
  onClose: () => void;
  onDelete: (deal: Deal) => void;
}) {
  const org = useMe().organization.id;
  const existing = deal && deal !== "new" ? deal : null;
  const companies = useCompanyOptions();
  const firstOpen = stages.find((s) => s.kind === "OPEN") ?? stages[0];
  const [form, setForm] = useState({
    title: existing?.title ?? "",
    companyId: existing?.companyId ?? "",
    contactId: existing?.contactId ?? "",
    stageId: existing?.stageId ?? firstOpen?.id ?? "",
    amount: existing ? String(existing.amount) : "",
    expectedCloseDate: existing?.expectedCloseDate ?? "",
    notes: existing?.notes ?? "",
  });
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const toast = useToast();
  const queryClient = useQueryClient();

  const contacts = useQuery({
    queryKey: [org, "contact-options", form.companyId],
    queryFn: () => api.get<PageResponse<Contact>>("/api/crm/contacts", { companyId: form.companyId, size: 100, sort: "lastName" }),
    enabled: deal !== null && form.companyId !== "",
    select: (page) => page.items,
  });

  const save = useMutation({
    mutationFn: (input: DealInput) =>
      existing ? api.put<Deal>(`/api/crm/deals/${existing.id}`, input) : api.post<Deal>("/api/crm/deals", input),
    onSuccess: () => {
      toast.success(existing ? "Deal updated" : "Deal created");
      void queryClient.invalidateQueries({ queryKey: orgScope(org) });
      onClose();
    },
    onError: (error) => {
      if (error instanceof ApiError && Object.keys(error.fieldErrors).length) setFieldErrors(error.fieldErrors);
      else toast.error(describeError(error));
    },
  });

  const set = (key: keyof typeof form) => (e: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement | HTMLSelectElement>) =>
    setForm((current) => ({ ...current, [key]: e.target.value }));

  const amount = Number(form.amount);
  const amountValid = form.amount !== "" && Number.isFinite(amount) && amount >= 0;

  function submit(event: FormEvent) {
    event.preventDefault();
    setFieldErrors({});
    save.mutate({
      title: form.title.trim(),
      companyId: form.companyId || null,
      contactId: form.companyId ? form.contactId || null : null,
      stageId: form.stageId,
      amount,
      expectedCloseDate: form.expectedCloseDate || null,
      notes: form.notes.trim() || null,
    });
  }

  return (
    <Sheet
      open={deal !== null}
      onClose={onClose}
      title={existing ? "Edit deal" : "New deal"}
      footer={
        <div className="flex items-center justify-between gap-2">
          {existing && canDelete ? (
            <Button variant="ghost" onClick={() => onDelete(existing)} className="text-danger hover:text-danger">
              Delete
            </Button>
          ) : (
            <span />
          )}
          <div className="flex gap-2">
            <Button onClick={onClose}>Cancel</Button>
            <Button
              type="submit"
              form="deal-form"
              variant="primary"
              loading={save.isPending}
              disabled={!form.title.trim() || !form.stageId || !amountValid}
            >
              {existing ? "Save changes" : "Create deal"}
            </Button>
          </div>
        </div>
      }
    >
      <form id="deal-form" onSubmit={submit} className="grid gap-4" noValidate>
        <Field label="Title" required error={fieldErrors.title}>
          <Input value={form.title} onChange={set("title")} invalid={!!fieldErrors.title} autoFocus />
        </Field>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Amount" required error={fieldErrors.amount}>
            <Input type="number" min="0" step="0.01" inputMode="decimal" value={form.amount} onChange={set("amount")} invalid={!!fieldErrors.amount} />
          </Field>
          <Field label="Stage" required>
            <Select value={form.stageId} onChange={set("stageId")}>
              {stages.map((stage) => (
                <option key={stage.id} value={stage.id}>
                  {stage.name}
                </option>
              ))}
            </Select>
          </Field>
        </div>
        <Field label="Company">
          <Select
            value={form.companyId}
            onChange={(e) => setForm((current) => ({ ...current, companyId: e.target.value, contactId: "" }))}
          >
            <option value="">No company</option>
            {companies.data?.map((company) => (
              <option key={company.id} value={company.id}>
                {company.name}
              </option>
            ))}
          </Select>
        </Field>
        <Field label="Contact" hint={form.companyId ? undefined : "Choose a company to pick one of its contacts."}>
          <Select value={form.contactId} onChange={set("contactId")} disabled={!form.companyId}>
            <option value="">No contact</option>
            {contacts.data?.map((contact) => (
              <option key={contact.id} value={contact.id}>
                {contact.firstName} {contact.lastName}
              </option>
            ))}
          </Select>
        </Field>
        <Field label="Expected close date" error={fieldErrors.expectedCloseDate}>
          <Input type="date" value={form.expectedCloseDate} onChange={set("expectedCloseDate")} />
        </Field>
        <Field label="Notes" error={fieldErrors.notes}>
          <Textarea value={form.notes} onChange={set("notes")} />
        </Field>
      </form>
    </Sheet>
  );
}
