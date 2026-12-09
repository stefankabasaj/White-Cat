"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Plus, Receipt } from "lucide-react";
import { useState, type FormEvent } from "react";
import { Badge, ExampleBadge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { DataTable, type Column } from "@/components/ui/data-table";
import { ConfirmDialog, Sheet } from "@/components/ui/dialog";
import { EmptyState } from "@/components/ui/empty-state";
import { Field, Input, Select } from "@/components/ui/field";
import { PageHeader } from "@/components/ui/page-header";
import { SearchInput } from "@/components/ui/search-input";
import { useToast } from "@/components/ui/toast";
import { ApiError, api, describeError } from "@/lib/api";
import { useAuth, useMe } from "@/lib/auth";
import { useProjectOptions } from "@/lib/crm-hooks";
import { enumLabel, formatDate, formatMoney, todayIso } from "@/lib/format";
import { keys, orgScope } from "@/lib/queries";
import { EXPENSE_CATEGORIES, type Expense, type ExpenseCategory, type ExpenseInput, type PageResponse } from "@/lib/types";
import { useListState } from "@/lib/use-list-state";

export default function ExpensesPage() {
  const me = useMe();
  const org = me.organization.id;
  const currency = me.organization.currency;
  const { can } = useAuth();
  const canWrite = can("MEMBER");
  const list = useListState({ key: "expenseDate", dir: "desc" });
  const [editing, setEditing] = useState<Expense | "new" | null>(null);
  const [deleting, setDeleting] = useState<Expense | null>(null);
  const toast = useToast();
  const queryClient = useQueryClient();

  const params = { q: list.q, category: list.filter, page: list.page, size: list.size, sort: list.sort.key, dir: list.sort.dir };
  const query = useQuery({
    queryKey: keys.expenses(org, params),
    queryFn: ({ signal }) => api.get<PageResponse<Expense>>("/api/expenses", params, signal),
    placeholderData: (previous) => previous,
  });

  const remove = useMutation({
    mutationFn: (id: string) => api.delete(`/api/expenses/${id}`),
    onSuccess: () => {
      toast.success("Expense deleted");
      return queryClient.invalidateQueries({ queryKey: orgScope(org) });
    },
    onError: (error) => toast.error(describeError(error)),
  });

  const columns: Column<Expense>[] = [
    {
      key: "description",
      header: "Expense",
      sortKey: "description",
      render: (e) => (
        <span className="flex items-center gap-2">
          <span className="font-medium text-fg">{e.description}</span>
          {e.demo ? <ExampleBadge /> : null}
        </span>
      ),
    },
    { key: "category", header: "Category", sortKey: "category", render: (e) => <Badge>{enumLabel(e.category)}</Badge> },
    { key: "vendor", header: "Vendor", render: (e) => <span className="text-fg-muted">{e.vendor ?? "—"}</span> },
    { key: "date", header: "Date", sortKey: "expenseDate", render: (e) => <span className="text-fg-subtle">{formatDate(e.expenseDate)}</span> },
    { key: "amount", header: "Amount", sortKey: "amount", render: (e) => <span className="tabular-nums text-fg">{formatMoney(e.amount, currency, { exact: true })}</span> },
  ];
  const filtered = Boolean(list.q || list.filter);

  return (
    <>
      <PageHeader
        title="Expenses"
        description="Money spent running the business."
        actions={
          canWrite ? (
            <Button variant="primary" icon={<Plus className="size-3.5" />} onClick={() => setEditing("new")}>
              New expense
            </Button>
          ) : null
        }
      />
      <div className="mb-3 flex flex-wrap items-center gap-2">
        <SearchInput className="w-full sm:w-64" value={list.q} onChange={list.setQ} placeholder="Search expenses" />
        <Select className="w-44" value={list.filter} onChange={(e) => list.setFilter(e.target.value)} aria-label="Filter by category">
          <option value="">All categories</option>
          {EXPENSE_CATEGORIES.map((category) => (
            <option key={category} value={category}>
              {enumLabel(category)}
            </option>
          ))}
        </Select>
      </div>
      <DataTable
        columns={columns}
        rows={query.data?.items}
        rowKey={(e) => e.id}
        loading={query.isFetching}
        error={query.error}
        onRetry={() => void query.refetch()}
        sort={list.sort}
        onSort={list.toggleSort}
        onRowClick={setEditing}
        empty={
          <EmptyState
            icon={Receipt}
            title={filtered ? "No expenses match your filters" : "No expenses yet"}
            description={filtered ? "Try a different search or category." : "Record an expense to see it in the finance overview."}
            action={!filtered && canWrite ? <Button variant="primary" onClick={() => setEditing("new")}>New expense</Button> : null}
          />
        }
        pagination={
          query.data
            ? { page: query.data.page, size: query.data.size, totalItems: query.data.totalItems, totalPages: query.data.totalPages, onChange: list.setPage }
            : undefined
        }
      />
      <ExpenseSheet
        key={editing === null ? "closed" : editing === "new" ? "new" : editing.id}
        expense={editing}
        currency={currency}
        canWrite={canWrite}
        canDelete={can("ADMIN")}
        onClose={() => setEditing(null)}
        onDelete={(e) => {
          setEditing(null);
          setDeleting(e);
        }}
      />
      <ConfirmDialog
        open={deleting !== null}
        onClose={() => setDeleting(null)}
        title="Delete expense?"
        description={`"${deleting?.description ?? ""}" will be permanently deleted.`}
        confirmLabel="Delete"
        destructive
        onConfirm={async () => {
          if (deleting) await remove.mutateAsync(deleting.id).catch(() => undefined);
        }}
      />
    </>
  );
}

function ExpenseSheet({
  expense,
  currency,
  canWrite,
  canDelete,
  onClose,
  onDelete,
}: {
  expense: Expense | "new" | null;
  currency: string;
  canWrite: boolean;
  canDelete: boolean;
  onClose: () => void;
  onDelete: (expense: Expense) => void;
}) {
  const org = useMe().organization.id;
  const existing = expense && expense !== "new" ? expense : null;
  const projects = useProjectOptions();
  const [form, setForm] = useState({
    description: existing?.description ?? "",
    category: (existing?.category ?? "OTHER") as ExpenseCategory,
    vendor: existing?.vendor ?? "",
    amount: existing ? String(existing.amount) : "",
    expenseDate: existing?.expenseDate ?? todayIso(),
    projectId: existing?.projectId ?? "",
  });
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const toast = useToast();
  const queryClient = useQueryClient();

  const save = useMutation({
    mutationFn: (input: ExpenseInput) =>
      existing ? api.put<Expense>(`/api/expenses/${existing.id}`, input) : api.post<Expense>("/api/expenses", input),
    onSuccess: () => {
      toast.success(existing ? "Expense updated" : "Expense recorded");
      void queryClient.invalidateQueries({ queryKey: orgScope(org) });
      onClose();
    },
    onError: (error) => {
      if (error instanceof ApiError && Object.keys(error.fieldErrors).length) setFieldErrors(error.fieldErrors);
      else toast.error(describeError(error));
    },
  });

  const set = (key: keyof typeof form) => (e: React.ChangeEvent<HTMLInputElement | HTMLSelectElement>) =>
    setForm((current) => ({ ...current, [key]: e.target.value }));

  const amount = Number(form.amount);
  const amountValid = form.amount !== "" && Number.isFinite(amount) && amount > 0;

  function submit(event: FormEvent) {
    event.preventDefault();
    setFieldErrors({});
    save.mutate({
      description: form.description.trim(),
      category: form.category,
      vendor: form.vendor.trim() || null,
      amount,
      expenseDate: form.expenseDate,
      projectId: form.projectId || null,
    });
  }

  return (
    <Sheet
      open={expense !== null}
      onClose={onClose}
      title={existing ? (canWrite ? "Edit expense" : "Expense") : "New expense"}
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
            <Button onClick={onClose}>{canWrite ? "Cancel" : "Close"}</Button>
            {canWrite ? (
              <Button type="submit" form="expense-form" variant="primary" loading={save.isPending} disabled={!form.description.trim() || !amountValid || !form.expenseDate}>
                {existing ? "Save changes" : "Record expense"}
              </Button>
            ) : null}
          </div>
        </div>
      }
    >
      <form id="expense-form" onSubmit={submit} className="grid gap-4" noValidate>
        <fieldset disabled={!canWrite} className="grid gap-4">
          <Field label="Description" required error={fieldErrors.description}>
            <Input value={form.description} onChange={set("description")} invalid={!!fieldErrors.description} autoFocus />
          </Field>
          <div className="grid gap-4 sm:grid-cols-2">
            <Field label="Amount" required error={fieldErrors.amount} hint={`In ${currency}.`}>
              <Input type="number" min="0.01" step="0.01" inputMode="decimal" value={form.amount} onChange={set("amount")} invalid={!!fieldErrors.amount || (form.amount !== "" && !amountValid)} />
            </Field>
            <Field label="Date" required error={fieldErrors.expenseDate}>
              <Input type="date" value={form.expenseDate} onChange={set("expenseDate")} />
            </Field>
          </div>
          <div className="grid gap-4 sm:grid-cols-2">
            <Field label="Category">
              <Select value={form.category} onChange={set("category")}>
                {EXPENSE_CATEGORIES.map((category) => (
                  <option key={category} value={category}>
                    {enumLabel(category)}
                  </option>
                ))}
              </Select>
            </Field>
            <Field label="Vendor" error={fieldErrors.vendor}>
              <Input value={form.vendor} onChange={set("vendor")} />
            </Field>
          </div>
          <Field label="Project">
            <Select value={form.projectId} onChange={set("projectId")}>
              <option value="">No project</option>
              {projects.data?.map((project) => (
                <option key={project.id} value={project.id}>
                  {project.name}
                </option>
              ))}
            </Select>
          </Field>
        </fieldset>
      </form>
    </Sheet>
  );
}
