"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Contact as ContactIcon, Plus } from "lucide-react";
import { useState, type FormEvent } from "react";
import { ExampleBadge } from "@/components/ui/badge";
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
import { useCompanyOptions } from "@/lib/crm-hooks";
import { formatDate } from "@/lib/format";
import { keys, orgScope } from "@/lib/queries";
import type { Company, Contact, ContactInput, PageResponse } from "@/lib/types";
import { useListState } from "@/lib/use-list-state";

export default function ContactsPage() {
  const org = useMe().organization.id;
  const { can } = useAuth();
  const canWrite = can("MEMBER");
  const list = useListState({ key: "lastName", dir: "asc" });
  const [editing, setEditing] = useState<Contact | "new" | null>(null);
  const [deleting, setDeleting] = useState<Contact | null>(null);
  const toast = useToast();
  const queryClient = useQueryClient();
  const companies = useCompanyOptions();

  const params = { q: list.q, companyId: list.filter, page: list.page, size: list.size, sort: list.sort.key, dir: list.sort.dir };
  const query = useQuery({
    queryKey: keys.contacts(org, params),
    queryFn: ({ signal }) => api.get<PageResponse<Contact>>("/api/crm/contacts", params, signal),
    placeholderData: (previous) => previous,
  });

  const remove = useMutation({
    mutationFn: (id: string) => api.delete(`/api/crm/contacts/${id}`),
    onSuccess: () => {
      toast.success("Contact deleted");
      return queryClient.invalidateQueries({ queryKey: orgScope(org) });
    },
    onError: (error) => toast.error(describeError(error)),
  });

  const columns: Column<Contact>[] = [
    {
      key: "name",
      header: "Name",
      sortKey: "lastName",
      render: (c) => (
        <span className="flex items-center gap-2">
          <span className="font-medium text-fg">
            {c.firstName} {c.lastName}
          </span>
          {c.demo ? <ExampleBadge /> : null}
        </span>
      ),
    },
    { key: "company", header: "Company", render: (c) => <span className="text-fg-muted">{c.companyName ?? "—"}</span> },
    { key: "jobTitle", header: "Title", render: (c) => <span className="text-fg-muted">{c.jobTitle ?? "—"}</span> },
    { key: "email", header: "Email", render: (c) => <span className="text-fg-muted">{c.email ?? "—"}</span> },
    { key: "createdAt", header: "Added", sortKey: "createdAt", render: (c) => <span className="text-fg-subtle">{formatDate(c.createdAt)}</span> },
  ];

  const filtered = Boolean(list.q || list.filter);

  return (
    <>
      <PageHeader
        title="Contacts"
        description="People at your clients and prospects."
        actions={
          canWrite ? (
            <Button variant="primary" icon={<Plus className="size-3.5" />} onClick={() => setEditing("new")}>
              New contact
            </Button>
          ) : null
        }
      />
      <div className="mb-3 flex flex-wrap items-center gap-2">
        <SearchInput className="w-full sm:w-64" value={list.q} onChange={list.setQ} placeholder="Search contacts" />
        <Select className="w-48" value={list.filter} onChange={(e) => list.setFilter(e.target.value)} aria-label="Filter by company">
          <option value="">All companies</option>
          {companies.data?.map((company) => (
            <option key={company.id} value={company.id}>
              {company.name}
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
            icon={ContactIcon}
            title={filtered ? "No contacts match your filters" : "No contacts yet"}
            description={filtered ? "Try a different search or clear the filter." : "Add the people you work with at each company."}
            action={
              !filtered && canWrite ? (
                <Button variant="primary" onClick={() => setEditing("new")}>
                  New contact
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
      <ContactSheet
        key={editing === null ? "closed" : editing === "new" ? "new" : editing.id}
        contact={editing}
        companies={companies.data ?? []}
        canDelete={can("ADMIN")}
        onClose={() => setEditing(null)}
        onDelete={(c) => {
          setEditing(null);
          setDeleting(c);
        }}
      />
      <ConfirmDialog
        open={deleting !== null}
        onClose={() => setDeleting(null)}
        title="Delete contact?"
        description={`${deleting?.firstName ?? ""} ${deleting?.lastName ?? ""} will be removed. Deals linked to this contact keep existing.`}
        confirmLabel="Delete"
        destructive
        onConfirm={async () => {
          if (deleting) await remove.mutateAsync(deleting.id).catch(() => undefined);
        }}
      />
    </>
  );
}

function ContactSheet({
  contact,
  companies,
  canDelete,
  onClose,
  onDelete,
}: {
  contact: Contact | "new" | null;
  companies: Company[];
  canDelete: boolean;
  onClose: () => void;
  onDelete: (contact: Contact) => void;
}) {
  const org = useMe().organization.id;
  const existing = contact && contact !== "new" ? contact : null;
  const [form, setForm] = useState({
    firstName: existing?.firstName ?? "",
    lastName: existing?.lastName ?? "",
    companyId: existing?.companyId ?? "",
    jobTitle: existing?.jobTitle ?? "",
    email: existing?.email ?? "",
    phone: existing?.phone ?? "",
    notes: existing?.notes ?? "",
  });
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const toast = useToast();
  const queryClient = useQueryClient();

  const save = useMutation({
    mutationFn: (input: ContactInput) =>
      existing ? api.put<Contact>(`/api/crm/contacts/${existing.id}`, input) : api.post<Contact>("/api/crm/contacts", input),
    onSuccess: () => {
      toast.success(existing ? "Contact updated" : "Contact created");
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

  function submit(event: FormEvent) {
    event.preventDefault();
    setFieldErrors({});
    const blankToNull = (v: string) => (v.trim() ? v.trim() : null);
    save.mutate({
      firstName: form.firstName.trim(),
      lastName: form.lastName.trim(),
      companyId: form.companyId || null,
      jobTitle: blankToNull(form.jobTitle),
      email: blankToNull(form.email),
      phone: blankToNull(form.phone),
      notes: blankToNull(form.notes),
    });
  }

  return (
    <Sheet
      open={contact !== null}
      onClose={onClose}
      title={existing ? "Edit contact" : "New contact"}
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
              form="contact-form"
              variant="primary"
              loading={save.isPending}
              disabled={!form.firstName.trim() || !form.lastName.trim()}
            >
              {existing ? "Save changes" : "Create contact"}
            </Button>
          </div>
        </div>
      }
    >
      <form id="contact-form" onSubmit={submit} className="grid gap-4" noValidate>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="First name" required error={fieldErrors.firstName}>
            <Input value={form.firstName} onChange={set("firstName")} invalid={!!fieldErrors.firstName} autoFocus />
          </Field>
          <Field label="Last name" required error={fieldErrors.lastName}>
            <Input value={form.lastName} onChange={set("lastName")} invalid={!!fieldErrors.lastName} />
          </Field>
        </div>
        <Field label="Company">
          <Select value={form.companyId} onChange={set("companyId")}>
            <option value="">No company</option>
            {companies.map((company) => (
              <option key={company.id} value={company.id}>
                {company.name}
              </option>
            ))}
          </Select>
        </Field>
        <Field label="Job title" error={fieldErrors.jobTitle}>
          <Input value={form.jobTitle} onChange={set("jobTitle")} />
        </Field>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Email" error={fieldErrors.email}>
            <Input type="email" value={form.email} onChange={set("email")} invalid={!!fieldErrors.email} />
          </Field>
          <Field label="Phone" error={fieldErrors.phone}>
            <Input value={form.phone} onChange={set("phone")} />
          </Field>
        </div>
        <Field label="Notes" error={fieldErrors.notes}>
          <Textarea value={form.notes} onChange={set("notes")} />
        </Field>
      </form>
    </Sheet>
  );
}
