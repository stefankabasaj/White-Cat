"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Building2, Plus } from "lucide-react";
import { useState, type FormEvent } from "react";
import { Badge, ExampleBadge, type Tone } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { DataTable, type Column } from "@/components/ui/data-table";
import { EmptyState } from "@/components/ui/empty-state";
import { Field, Input, Select, Textarea } from "@/components/ui/field";
import { PageHeader } from "@/components/ui/page-header";
import { SearchInput } from "@/components/ui/search-input";
import { ConfirmDialog, Sheet } from "@/components/ui/dialog";
import { useToast } from "@/components/ui/toast";
import { ApiError, api, describeError } from "@/lib/api";
import { useAuth, useMe } from "@/lib/auth";
import { formatDate } from "@/lib/format";
import { keys, orgScope } from "@/lib/queries";
import { COMPANY_TYPES, type Company, type CompanyInput, type CompanyType, type PageResponse } from "@/lib/types";
import { useListState } from "@/lib/use-list-state";

const TYPE_TONE: Record<CompanyType, Tone> = { CLIENT: "success", PROSPECT: "accent", PARTNER: "neutral", INACTIVE: "neutral" };
const label = (type: string) => type.charAt(0) + type.slice(1).toLowerCase();

export default function CompaniesPage() {
  const org = useMe().organization.id;
  const { can } = useAuth();
  const canWrite = can("MEMBER");
  const list = useListState({ key: "name", dir: "asc" });
  const [editing, setEditing] = useState<Company | "new" | null>(null);
  const [deleting, setDeleting] = useState<Company | null>(null);
  const toast = useToast();
  const queryClient = useQueryClient();

  const params = { q: list.q, type: list.filter, page: list.page, size: list.size, sort: list.sort.key, dir: list.sort.dir };
  const query = useQuery({
    queryKey: keys.companies(org, params),
    queryFn: ({ signal }) => api.get<PageResponse<Company>>("/api/crm/companies", params, signal),
    placeholderData: (previous) => previous,
  });

  const remove = useMutation({
    mutationFn: (id: string) => api.delete(`/api/crm/companies/${id}`),
    onSuccess: () => {
      toast.success("Company deleted");
      return queryClient.invalidateQueries({ queryKey: orgScope(org) });
    },
    onError: (error) => toast.error(describeError(error)),
  });

  const columns: Column<Company>[] = [
    {
      key: "name",
      header: "Name",
      sortKey: "name",
      render: (c) => (
        <span className="flex items-center gap-2">
          <span className="font-medium text-fg">{c.name}</span>
          {c.demo ? <ExampleBadge /> : null}
        </span>
      ),
    },
    { key: "type", header: "Type", sortKey: "type", render: (c) => <Badge tone={TYPE_TONE[c.type]}>{label(c.type)}</Badge> },
    { key: "industry", header: "Industry", render: (c) => <span className="text-fg-muted">{c.industry ?? "—"}</span> },
    { key: "email", header: "Email", render: (c) => <span className="text-fg-muted">{c.email ?? "—"}</span> },
    { key: "createdAt", header: "Added", sortKey: "createdAt", render: (c) => <span className="text-fg-subtle">{formatDate(c.createdAt)}</span> },
  ];

  return (
    <>
      <PageHeader
        title="Companies"
        description="Clients, prospects and partners."
        actions={
          canWrite ? (
            <Button variant="primary" icon={<Plus className="size-3.5" />} onClick={() => setEditing("new")}>
              New company
            </Button>
          ) : null
        }
      />
      <div className="mb-3 flex flex-wrap items-center gap-2">
        <SearchInput className="w-full sm:w-64" value={list.q} onChange={list.setQ} placeholder="Search companies" />
        <Select className="w-36" value={list.filter} onChange={(e) => list.setFilter(e.target.value)} aria-label="Filter by type">
          <option value="">All types</option>
          {COMPANY_TYPES.map((type) => (
            <option key={type} value={type}>
              {label(type)}
            </option>
          ))}
        </Select>
      </div>
      <DataTable
        columns={columns}
        rows={query.data?.items}
        rowKey={(c) => c.id}
        loading={query.isFetching}
        error={query.error}
        onRetry={() => void query.refetch()}
        sort={list.sort}
        onSort={list.toggleSort}
        onRowClick={canWrite ? (c) => setEditing(c) : undefined}
        empty={
          <EmptyState
            icon={Building2}
            title={list.q || list.filter ? "No companies match your filters" : "No companies yet"}
            description={list.q || list.filter ? "Try a different search or clear the filter." : "Add the first client or prospect to start tracking deals."}
            action={
              !list.q && !list.filter && canWrite ? (
                <Button variant="primary" onClick={() => setEditing("new")}>
                  New company
                </Button>
              ) : null
            }
          />
        }
        pagination={
          query.data
            ? { page: query.data.page, size: query.data.size, totalItems: query.data.totalItems, totalPages: query.data.totalPages, onChange: list.setPage }
            : undefined
        }
      />

      <CompanySheet
        key={editing === null ? "closed" : editing === "new" ? "new" : editing.id}
        company={editing}
        onClose={() => setEditing(null)}
        onDelete={(c) => {
          setEditing(null);
          setDeleting(c);
        }}
        canDelete={can("ADMIN")}
      />
      <ConfirmDialog
        open={deleting !== null}
        onClose={() => setDeleting(null)}
        title="Delete company?"
        description={`"${deleting?.name ?? ""}" will be removed. Contacts and deals linked to it keep existing but lose the company link.`}
        confirmLabel="Delete"
        destructive
        onConfirm={async () => {
          if (deleting) await remove.mutateAsync(deleting.id).catch(() => undefined);
        }}
      />
    </>
  );
}

function CompanySheet({
  company,
  onClose,
  onDelete,
  canDelete,
}: {
  company: Company | "new" | null;
  onClose: () => void;
  onDelete: (company: Company) => void;
  canDelete: boolean;
}) {
  const org = useMe().organization.id;
  const existing = company && company !== "new" ? company : null;
  const [form, setForm] = useState<CompanyInput>({
    name: existing?.name ?? "",
    type: existing?.type ?? "PROSPECT",
    website: existing?.website ?? "",
    industry: existing?.industry ?? "",
    email: existing?.email ?? "",
    phone: existing?.phone ?? "",
    notes: existing?.notes ?? "",
  });
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const toast = useToast();
  const queryClient = useQueryClient();

  const save = useMutation({
    mutationFn: (input: CompanyInput) =>
      existing ? api.put<Company>(`/api/crm/companies/${existing.id}`, input) : api.post<Company>("/api/crm/companies", input),
    onSuccess: () => {
      toast.success(existing ? "Company updated" : "Company created");
      void queryClient.invalidateQueries({ queryKey: orgScope(org) });
      onClose();
    },
    onError: (error) => {
      if (error instanceof ApiError && Object.keys(error.fieldErrors).length) setFieldErrors(error.fieldErrors);
      else toast.error(describeError(error));
    },
  });

  const set = (key: keyof CompanyInput) => (e: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement | HTMLSelectElement>) =>
    setForm((current) => ({ ...current, [key]: e.target.value }));

  function submit(event: FormEvent) {
    event.preventDefault();
    setFieldErrors({});
    const blankToNull = (v: string | null | undefined) => (v && v.trim() ? v.trim() : null);
    save.mutate({
      name: form.name.trim(),
      type: form.type,
      website: blankToNull(form.website),
      industry: blankToNull(form.industry),
      email: blankToNull(form.email),
      phone: blankToNull(form.phone),
      notes: blankToNull(form.notes),
    });
  }

  return (
    <Sheet
      open={company !== null}
      onClose={onClose}
      title={existing ? "Edit company" : "New company"}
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
            <Button type="submit" form="company-form" variant="primary" loading={save.isPending} disabled={!form.name.trim()}>
              {existing ? "Save changes" : "Create company"}
            </Button>
          </div>
        </div>
      }
    >
      <form id="company-form" onSubmit={submit} className="grid gap-4" noValidate>
        <Field label="Name" required error={fieldErrors.name}>
          <Input value={form.name} onChange={set("name")} invalid={!!fieldErrors.name} autoFocus />
        </Field>
        <Field label="Type">
          <Select value={form.type} onChange={set("type")}>
            {COMPANY_TYPES.map((type) => (
              <option key={type} value={type}>
                {label(type)}
              </option>
            ))}
          </Select>
        </Field>
        <Field label="Industry" error={fieldErrors.industry}>
          <Input value={form.industry ?? ""} onChange={set("industry")} />
        </Field>
        <Field label="Website" error={fieldErrors.website}>
          <Input value={form.website ?? ""} onChange={set("website")} placeholder="https://" invalid={!!fieldErrors.website} />
        </Field>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Email" error={fieldErrors.email}>
            <Input type="email" value={form.email ?? ""} onChange={set("email")} invalid={!!fieldErrors.email} />
          </Field>
          <Field label="Phone" error={fieldErrors.phone}>
            <Input value={form.phone ?? ""} onChange={set("phone")} />
          </Field>
        </div>
        <Field label="Notes" error={fieldErrors.notes}>
          <Textarea value={form.notes ?? ""} onChange={set("notes")} />
        </Field>
      </form>
    </Sheet>
  );
}
