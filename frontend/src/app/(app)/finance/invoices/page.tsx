"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { FileText, Plus, Trash2 } from "lucide-react";
import { useState, type FormEvent } from "react";
import { Badge, ExampleBadge, type Tone } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { DataTable, type Column } from "@/components/ui/data-table";
import { ConfirmDialog, Sheet } from "@/components/ui/dialog";
import { EmptyState } from "@/components/ui/empty-state";
import { Field, Input, Select, Textarea } from "@/components/ui/field";
import { PageHeader } from "@/components/ui/page-header";
import { SearchInput } from "@/components/ui/search-input";
import { useToast } from "@/components/ui/toast";
import { ApiError, api, describeError } from "@/lib/api";
import { useAuth, useMe } from "@/lib/auth";
import { useCompanyOptions, useProjectOptions } from "@/lib/crm-hooks";
import { enumLabel, formatDate, formatMoney, todayIso } from "@/lib/format";
import { keys, orgScope } from "@/lib/queries";
import {
  INVOICE_STATUSES,
  INVOICE_TRANSITIONS,
  type Invoice,
  type InvoiceInput,
  type InvoiceStatus,
  type PageResponse,
} from "@/lib/types";
import { useListState } from "@/lib/use-list-state";

const STATUS_TONE: Record<InvoiceStatus, Tone> = { DRAFT: "neutral", SENT: "accent", PAID: "success", VOID: "neutral" };

/** Button label for moving an invoice from one status to another. */
function transitionLabel(from: InvoiceStatus, to: InvoiceStatus): string {
  if (to === "SENT") return from === "PAID" ? "Undo payment" : "Mark as sent";
  if (to === "PAID") return "Mark as paid";
  if (to === "DRAFT") return "Back to draft";
  return "Void";
}

/** Why the form is read-only, and the way back to an editable draft. */
function editHint(status: InvoiceStatus, canWrite: boolean): string {
  if (!canWrite || status === "DRAFT") return "";
  if (status === "SENT") return " · to edit, move it back to draft";
  if (status === "PAID") return " · undo the payment to make changes";
  return " · voided invoices are read-only";
}

function StatusBadge({ invoice }: { invoice: Invoice }) {
  if (invoice.overdue) return <Badge tone="danger">Overdue</Badge>;
  return <Badge tone={STATUS_TONE[invoice.status]}>{enumLabel(invoice.status)}</Badge>;
}

export default function InvoicesPage() {
  const me = useMe();
  const org = me.organization.id;
  const currency = me.organization.currency;
  const { can } = useAuth();
  const canWrite = can("MEMBER");
  const list = useListState({ key: "issueDate", dir: "desc" });
  const [overdueOnly, setOverdueOnly] = useState(false);
  const [editing, setEditing] = useState<Invoice | "new" | null>(null);
  const [deleting, setDeleting] = useState<Invoice | null>(null);
  const toast = useToast();
  const queryClient = useQueryClient();

  const params = {
    q: list.q,
    status: list.filter,
    overdue: overdueOnly ? "true" : "",
    page: list.page,
    size: list.size,
    sort: list.sort.key,
    dir: list.sort.dir,
  };
  const query = useQuery({
    queryKey: keys.invoices(org, params),
    queryFn: ({ signal }) => api.get<PageResponse<Invoice>>("/api/invoices", params, signal),
    placeholderData: (previous) => previous,
  });

  const remove = useMutation({
    mutationFn: (id: string) => api.delete(`/api/invoices/${id}`),
    onSuccess: () => {
      toast.success("Invoice deleted");
      return queryClient.invalidateQueries({ queryKey: orgScope(org) });
    },
    onError: (error) => toast.error(describeError(error)),
  });

  const columns: Column<Invoice>[] = [
    {
      key: "number",
      header: "Invoice",
      sortKey: "number",
      render: (i) => (
        <span className="flex items-center gap-2">
          <span className="font-medium text-fg">{i.number}</span>
          {i.demo ? <ExampleBadge /> : null}
        </span>
      ),
    },
    { key: "client", header: "Client", render: (i) => <span className="text-fg-muted">{i.companyName ?? "—"}</span> },
    { key: "status", header: "Status", sortKey: "status", render: (i) => <StatusBadge invoice={i} /> },
    { key: "issued", header: "Issued", sortKey: "issueDate", render: (i) => <span className="text-fg-subtle">{formatDate(i.issueDate)}</span> },
    { key: "due", header: "Due", sortKey: "dueDate", render: (i) => <span className="text-fg-subtle">{formatDate(i.dueDate)}</span> },
    { key: "total", header: "Total", render: (i) => <span className="tabular-nums text-fg">{formatMoney(i.total, currency, { exact: true })}</span> },
  ];
  const filtered = Boolean(list.q || list.filter || overdueOnly);

  return (
    <>
      <PageHeader
        title="Invoices"
        description="Draft, send and track payment. Totals are calculated from the line items."
        actions={
          canWrite ? (
            <Button variant="primary" icon={<Plus className="size-3.5" />} onClick={() => setEditing("new")}>
              New invoice
            </Button>
          ) : null
        }
      />
      <div className="mb-3 flex flex-wrap items-center gap-2">
        <SearchInput className="w-full sm:w-64" value={list.q} onChange={list.setQ} placeholder="Search invoices" />
        <Select className="w-36" value={list.filter} onChange={(e) => list.setFilter(e.target.value)} aria-label="Filter by status">
          <option value="">All statuses</option>
          {INVOICE_STATUSES.map((status) => (
            <option key={status} value={status}>
              {enumLabel(status)}
            </option>
          ))}
        </Select>
        <label className="flex items-center gap-2 text-[13px] text-fg-muted">
          <input
            type="checkbox"
            checked={overdueOnly}
            onChange={(e) => {
              setOverdueOnly(e.target.checked);
              list.setPage(0);
            }}
          />
          Overdue only
        </label>
      </div>
      <DataTable
        columns={columns}
        rows={query.data?.items}
        rowKey={(i) => i.id}
        loading={query.isFetching}
        error={query.error}
        onRetry={() => void query.refetch()}
        sort={list.sort}
        onSort={list.toggleSort}
        onRowClick={setEditing}
        empty={
          <EmptyState
            icon={FileText}
            title={filtered ? "No invoices match your filters" : "No invoices yet"}
            description={filtered ? "Try a different search or status." : "Create an invoice, add line items, then mark it as sent."}
            action={!filtered && canWrite ? <Button variant="primary" onClick={() => setEditing("new")}>New invoice</Button> : null}
          />
        }
        pagination={
          query.data
            ? { page: query.data.page, size: query.data.size, totalItems: query.data.totalItems, totalPages: query.data.totalPages, onChange: list.setPage }
            : undefined
        }
      />
      <InvoiceSheet
        key={editing === null ? "closed" : editing === "new" ? "new" : `${editing.id}-${editing.updatedAt}`}
        invoice={editing}
        currency={currency}
        canWrite={canWrite}
        canDelete={can("ADMIN")}
        onClose={() => setEditing(null)}
        onDelete={(i) => {
          setEditing(null);
          setDeleting(i);
        }}
      />
      <ConfirmDialog
        open={deleting !== null}
        onClose={() => setDeleting(null)}
        title="Delete invoice?"
        description={`${deleting?.number ?? ""} and its line items will be permanently deleted.`}
        confirmLabel="Delete"
        destructive
        onConfirm={async () => {
          if (deleting) await remove.mutateAsync(deleting.id).catch(() => undefined);
        }}
      />
    </>
  );
}

interface LineForm {
  description: string;
  quantity: string;
  unitPrice: string;
}

const emptyLine = (): LineForm => ({ description: "", quantity: "1", unitPrice: "" });
const lineAmount = (line: LineForm) => Math.round(Number(line.quantity) * Number(line.unitPrice) * 100) / 100;
const lineValid = (line: LineForm) =>
  line.description.trim() !== "" && Number(line.quantity) > 0 && line.unitPrice !== "" && Number(line.unitPrice) >= 0 && Number.isFinite(lineAmount(line));

function InvoiceSheet({
  invoice,
  currency,
  canWrite,
  canDelete,
  onClose,
  onDelete,
}: {
  invoice: Invoice | "new" | null;
  currency: string;
  canWrite: boolean;
  canDelete: boolean;
  onClose: () => void;
  onDelete: (invoice: Invoice) => void;
}) {
  const org = useMe().organization.id;
  const existing = invoice && invoice !== "new" ? invoice : null;
  const editable = canWrite && (existing === null || existing.status === "DRAFT");
  const companies = useCompanyOptions();
  const projects = useProjectOptions();
  const [form, setForm] = useState({
    companyId: existing?.companyId ?? "",
    projectId: existing?.projectId ?? "",
    issueDate: existing?.issueDate ?? todayIso(),
    dueDate: existing?.dueDate ?? todayIso(14),
    notes: existing?.notes ?? "",
  });
  const [lines, setLines] = useState<LineForm[]>(
    existing ? existing.items.map((item) => ({ description: item.description, quantity: String(item.quantity), unitPrice: String(item.unitPrice) })) : [emptyLine()],
  );
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const toast = useToast();
  const queryClient = useQueryClient();

  const refresh = () => queryClient.invalidateQueries({ queryKey: orgScope(org) });

  const save = useMutation({
    mutationFn: (input: InvoiceInput) =>
      existing ? api.put<Invoice>(`/api/invoices/${existing.id}`, input) : api.post<Invoice>("/api/invoices", input),
    onSuccess: () => {
      toast.success(existing ? "Invoice updated" : "Invoice created");
      void refresh();
      onClose();
    },
    onError: (error) => {
      if (error instanceof ApiError && Object.keys(error.fieldErrors).length) setFieldErrors(error.fieldErrors);
      else toast.error(describeError(error));
    },
  });

  const changeStatus = useMutation({
    mutationFn: (status: InvoiceStatus) => api.patch<Invoice>(`/api/invoices/${existing?.id}/status`, { status }),
    onSuccess: (updated) => {
      toast.success(`${updated.number} is now ${enumLabel(updated.status).toLowerCase()}`);
      void refresh();
      onClose();
    },
    onError: (error) => toast.error(describeError(error)),
  });

  const set = (key: keyof typeof form) => (e: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement | HTMLSelectElement>) =>
    setForm((current) => ({ ...current, [key]: e.target.value }));
  const setLine = (index: number, key: keyof LineForm) => (e: React.ChangeEvent<HTMLInputElement>) =>
    setLines((current) => current.map((line, i) => (i === index ? { ...line, [key]: e.target.value } : line)));

  const datesValid = !form.issueDate || !form.dueDate || form.dueDate >= form.issueDate;
  const allLinesValid = lines.length > 0 && lines.every(lineValid);
  const total = lines.reduce((sum, line) => sum + (lineValid(line) ? lineAmount(line) : 0), 0);

  function submit(event: FormEvent) {
    event.preventDefault();
    setFieldErrors({});
    save.mutate({
      companyId: form.companyId || null,
      projectId: form.projectId || null,
      issueDate: form.issueDate,
      dueDate: form.dueDate,
      notes: form.notes.trim() || null,
      items: lines.map((line) => ({ description: line.description.trim(), quantity: Number(line.quantity), unitPrice: Number(line.unitPrice) })),
    });
  }

  const nextStatuses = existing && canWrite ? INVOICE_TRANSITIONS[existing.status] : [];
  const canDeleteNow = existing !== null && canDelete && (existing.status === "DRAFT" || existing.status === "VOID");

  return (
    <Sheet
      open={invoice !== null}
      onClose={onClose}
      title={existing ? existing.number : "New invoice"}
      description={
        existing
          ? `${enumLabel(existing.status)}${existing.overdue ? " · overdue" : ""}${editHint(existing.status, canWrite)}`
          : undefined
      }
      footer={
        <div className="flex flex-wrap items-center justify-between gap-2">
          {canDeleteNow && existing ? (
            <Button variant="ghost" onClick={() => onDelete(existing)} className="text-danger hover:text-danger">
              Delete
            </Button>
          ) : (
            <span />
          )}
          <div className="flex flex-wrap gap-2">
            {nextStatuses.map((status) => (
              <Button key={status} loading={changeStatus.isPending && changeStatus.variables === status} onClick={() => changeStatus.mutate(status)} variant={status === "SENT" || status === "PAID" ? "primary" : "secondary"}>
                {transitionLabel(existing!.status, status)}
              </Button>
            ))}
            <Button onClick={onClose}>{editable ? "Cancel" : "Close"}</Button>
            {editable ? (
              <Button type="submit" form="invoice-form" variant="primary" loading={save.isPending} disabled={!allLinesValid || !datesValid || !form.issueDate || !form.dueDate}>
                {existing ? "Save changes" : "Create invoice"}
              </Button>
            ) : null}
          </div>
        </div>
      }
    >
      <form id="invoice-form" onSubmit={submit} className="grid gap-4" noValidate>
        <fieldset disabled={!editable} className="grid gap-4">
          <Field label="Client">
            <Select value={form.companyId} onChange={set("companyId")}>
              <option value="">No client</option>
              {companies.data?.map((company) => (
                <option key={company.id} value={company.id}>
                  {company.name}
                </option>
              ))}
            </Select>
          </Field>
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
          <div className="grid gap-4 sm:grid-cols-2">
            <Field label="Issue date" required error={fieldErrors.issueDate}>
              <Input type="date" value={form.issueDate} onChange={set("issueDate")} />
            </Field>
            <Field label="Due date" required error={datesValid ? fieldErrors.dueDate : "Due date can't be before the issue date"}>
              <Input type="date" value={form.dueDate} onChange={set("dueDate")} invalid={!datesValid} />
            </Field>
          </div>

          <div>
            <p className="mb-1.5 text-[13px] font-medium text-fg">Line items</p>
            {fieldErrors.items ? <p className="mb-1.5 text-xs text-danger">{fieldErrors.items}</p> : null}
            <ul className="grid gap-2">
              {lines.map((line, index) => (
                <li key={index} className="grid grid-cols-[1fr_4.5rem_6rem_auto] items-center gap-2">
                  <Input aria-label={`Description, line ${index + 1}`} placeholder="Description" value={line.description} onChange={setLine(index, "description")} />
                  <Input aria-label={`Quantity, line ${index + 1}`} type="number" min="0.01" step="0.01" inputMode="decimal" value={line.quantity} onChange={setLine(index, "quantity")} />
                  <Input aria-label={`Unit price, line ${index + 1}`} type="number" min="0" step="0.01" inputMode="decimal" placeholder="Price" value={line.unitPrice} onChange={setLine(index, "unitPrice")} />
                  {editable ? (
                    <Button
                      variant="ghost"
                      size="sm"
                      className="px-1.5"
                      aria-label={`Remove line ${index + 1}`}
                      disabled={lines.length === 1}
                      onClick={() => setLines((current) => current.filter((_, i) => i !== index))}
                    >
                      <Trash2 className="size-3.5" />
                    </Button>
                  ) : (
                    <span />
                  )}
                </li>
              ))}
            </ul>
            {editable ? (
              <Button variant="ghost" size="sm" className="mt-2" icon={<Plus className="size-3.5" />} onClick={() => setLines((current) => [...current, emptyLine()])} disabled={lines.length >= 100}>
                Add line
              </Button>
            ) : null}
            <p className="mt-3 flex items-baseline justify-between border-t border-border pt-3 text-[13px]">
              <span className="text-fg-muted">Total ({currency})</span>
              <span className="text-base font-semibold text-fg tabular-nums" data-testid="invoice-total">
                {formatMoney(total, currency, { exact: true })}
              </span>
            </p>
          </div>

          <Field label="Notes" error={fieldErrors.notes}>
            <Textarea value={form.notes} onChange={set("notes")} />
          </Field>
        </fieldset>
      </form>
    </Sheet>
  );
}
