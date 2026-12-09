"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { FolderKanban, Plus } from "lucide-react";
import Link from "next/link";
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
import { useCompanyOptions, useMemberOptions } from "@/lib/crm-hooks";
import { enumLabel, formatDate, formatMoney } from "@/lib/format";
import { keys, orgScope } from "@/lib/queries";
import { PROJECT_STATUSES, type PageResponse, type Project, type ProjectInput, type ProjectStatus } from "@/lib/types";
import { useListState } from "@/lib/use-list-state";

const STATUS_TONE: Record<ProjectStatus, Tone> = {
  PLANNED: "neutral",
  ACTIVE: "accent",
  ON_HOLD: "warning",
  COMPLETED: "success",
  CANCELLED: "neutral",
};

export default function ProjectsPage() {
  const me = useMe();
  const org = me.organization.id;
  const { can } = useAuth();
  const canWrite = can("MEMBER");
  const list = useListState({ key: "updatedAt", dir: "desc" });
  const [editing, setEditing] = useState<Project | "new" | null>(null);
  const [deleting, setDeleting] = useState<Project | null>(null);
  const toast = useToast();
  const queryClient = useQueryClient();

  const params = { q: list.q, status: list.filter, page: list.page, size: list.size, sort: list.sort.key, dir: list.sort.dir };
  const query = useQuery({
    queryKey: keys.projects(org, params),
    queryFn: ({ signal }) => api.get<PageResponse<Project>>("/api/projects", params, signal),
    placeholderData: (previous) => previous,
  });

  const remove = useMutation({
    mutationFn: (id: string) => api.delete(`/api/projects/${id}`),
    onSuccess: () => {
      toast.success("Project deleted");
      return queryClient.invalidateQueries({ queryKey: orgScope(org) });
    },
    onError: (error) => toast.error(describeError(error)),
  });

  const columns: Column<Project>[] = [
    {
      key: "name",
      header: "Project",
      sortKey: "name",
      render: (p) => (
        <span className="flex items-center gap-2">
          <span className="font-medium text-fg">{p.name}</span>
          {p.demo ? <ExampleBadge /> : null}
        </span>
      ),
    },
    { key: "status", header: "Status", sortKey: "status", render: (p) => <Badge tone={STATUS_TONE[p.status]}>{enumLabel(p.status)}</Badge> },
    { key: "company", header: "Client", render: (p) => <span className="text-fg-muted">{p.companyName ?? "—"}</span> },
    { key: "progress", header: "Progress", render: (p) => <Progress done={p.doneCount} total={p.taskCount} /> },
    { key: "dueDate", header: "Due", sortKey: "dueDate", render: (p) => <span className="text-fg-subtle">{formatDate(p.dueDate)}</span> },
  ];
  const filtered = Boolean(list.q || list.filter);

  return (
    <>
      <PageHeader
        title="Projects"
        description="Client work in progress, with progress calculated from its tasks."
        actions={
          canWrite ? (
            <Button variant="primary" icon={<Plus className="size-3.5" />} onClick={() => setEditing("new")}>
              New project
            </Button>
          ) : null
        }
      />
      <div className="mb-3 flex flex-wrap items-center gap-2">
        <SearchInput className="w-full sm:w-64" value={list.q} onChange={list.setQ} placeholder="Search projects" />
        <Select className="w-40" value={list.filter} onChange={(e) => list.setFilter(e.target.value)} aria-label="Filter by status">
          <option value="">All statuses</option>
          {PROJECT_STATUSES.map((status) => (
            <option key={status} value={status}>
              {enumLabel(status)}
            </option>
          ))}
        </Select>
      </div>
      <DataTable
        columns={columns}
        rows={query.data?.items}
        rowKey={(p) => p.id}
        loading={query.isFetching}
        error={query.error}
        onRetry={() => void query.refetch()}
        sort={list.sort}
        onSort={list.toggleSort}
        onRowClick={setEditing}
        empty={
          <EmptyState
            icon={FolderKanban}
            title={filtered ? "No projects match your filters" : "No projects yet"}
            description={filtered ? "Try a different search or status." : "Create a project, then break it into tasks."}
            action={!filtered && canWrite ? <Button variant="primary" onClick={() => setEditing("new")}>New project</Button> : null}
          />
        }
        pagination={
          query.data
            ? { page: query.data.page, size: query.data.size, totalItems: query.data.totalItems, totalPages: query.data.totalPages, onChange: list.setPage }
            : undefined
        }
      />
      <ProjectSheet
        key={editing === null ? "closed" : editing === "new" ? "new" : editing.id}
        project={editing}
        currency={me.organization.currency}
        canWrite={canWrite}
        canDelete={can("ADMIN")}
        onClose={() => setEditing(null)}
        onDelete={(p) => {
          setEditing(null);
          setDeleting(p);
        }}
      />
      <ConfirmDialog
        open={deleting !== null}
        onClose={() => setDeleting(null)}
        title="Delete project?"
        description={`"${deleting?.name ?? ""}" and all of its ${deleting?.taskCount ?? 0} tasks will be permanently deleted.`}
        confirmLabel="Delete"
        destructive
        onConfirm={async () => {
          if (deleting) await remove.mutateAsync(deleting.id).catch(() => undefined);
        }}
      />
    </>
  );
}

function Progress({ done, total }: { done: number; total: number }) {
  if (total === 0) return <span className="text-fg-subtle">No tasks</span>;
  const ratio = done / total;
  return (
    <span className="flex items-center gap-2">
      <span
        className="h-1.5 w-24 overflow-hidden rounded-full bg-surface-3"
        role="meter"
        aria-valuenow={done}
        aria-valuemin={0}
        aria-valuemax={total}
        aria-label="Tasks done"
      >
        <span className="block h-full bg-accent" style={{ width: `${ratio * 100}%` }} />
      </span>
      <span className="text-xs text-fg-subtle tabular-nums">
        {done}/{total}
      </span>
    </span>
  );
}

function ProjectSheet({
  project,
  currency,
  canWrite,
  canDelete,
  onClose,
  onDelete,
}: {
  project: Project | "new" | null;
  currency: string;
  canWrite: boolean;
  canDelete: boolean;
  onClose: () => void;
  onDelete: (project: Project) => void;
}) {
  const org = useMe().organization.id;
  const existing = project && project !== "new" ? project : null;
  const companies = useCompanyOptions();
  const members = useMemberOptions();
  const [form, setForm] = useState({
    name: existing?.name ?? "",
    description: existing?.description ?? "",
    status: (existing?.status ?? "PLANNED") as ProjectStatus,
    companyId: existing?.companyId ?? "",
    ownerId: existing?.ownerId ?? "",
    startDate: existing?.startDate ?? "",
    dueDate: existing?.dueDate ?? "",
    budget: existing?.budget != null ? String(existing.budget) : "",
  });
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const toast = useToast();
  const queryClient = useQueryClient();

  const save = useMutation({
    mutationFn: (input: ProjectInput) =>
      existing ? api.put<Project>(`/api/projects/${existing.id}`, input) : api.post<Project>("/api/projects", input),
    onSuccess: () => {
      toast.success(existing ? "Project updated" : "Project created");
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

  const budget = form.budget === "" ? null : Number(form.budget);
  const budgetValid = budget === null || (Number.isFinite(budget) && budget >= 0);
  const datesValid = !form.startDate || !form.dueDate || form.dueDate >= form.startDate;

  function submit(event: FormEvent) {
    event.preventDefault();
    setFieldErrors({});
    save.mutate({
      name: form.name.trim(),
      description: form.description.trim() || null,
      status: form.status,
      companyId: form.companyId || null,
      ownerId: form.ownerId || null,
      startDate: form.startDate || null,
      dueDate: form.dueDate || null,
      budget,
    });
  }

  return (
    <Sheet
      open={project !== null}
      onClose={onClose}
      title={existing ? (canWrite ? "Edit project" : "Project") : "New project"}
      description={existing ? `${existing.doneCount} of ${existing.taskCount} tasks done${existing.budget != null ? ` · budget ${formatMoney(existing.budget, currency)}` : ""}` : undefined}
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
            {existing ? (
              <Link
                href={`/tasks?project=${existing.id}`}
                className="inline-flex h-8 items-center rounded-md border border-border-strong px-3 text-[13px] font-medium text-fg hover:bg-surface-2"
              >
                View tasks
              </Link>
            ) : null}
            <Button onClick={onClose}>{canWrite ? "Cancel" : "Close"}</Button>
            {canWrite ? (
              <Button
                type="submit"
                form="project-form"
                variant="primary"
                loading={save.isPending}
                disabled={!form.name.trim() || !budgetValid || !datesValid}
              >
                {existing ? "Save changes" : "Create project"}
              </Button>
            ) : null}
          </div>
        </div>
      }
    >
      <form id="project-form" onSubmit={submit} className="grid gap-4" noValidate>
        <fieldset disabled={!canWrite} className="grid gap-4">
          <Field label="Name" required error={fieldErrors.name}>
            <Input value={form.name} onChange={set("name")} invalid={!!fieldErrors.name} autoFocus />
          </Field>
          <div className="grid gap-4 sm:grid-cols-2">
            <Field label="Status">
              <Select value={form.status} onChange={set("status")}>
                {PROJECT_STATUSES.map((status) => (
                  <option key={status} value={status}>
                    {enumLabel(status)}
                  </option>
                ))}
              </Select>
            </Field>
            <Field label="Budget" error={fieldErrors.budget} hint={`In ${currency}.`}>
              <Input type="number" min="0" step="0.01" inputMode="decimal" value={form.budget} onChange={set("budget")} invalid={!!fieldErrors.budget || !budgetValid} />
            </Field>
          </div>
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
          <Field label="Owner">
            <Select value={form.ownerId} onChange={set("ownerId")}>
              <option value="">Unassigned</option>
              {members.data?.map((member) => (
                <option key={member.userId} value={member.userId}>
                  {member.fullName}
                </option>
              ))}
            </Select>
          </Field>
          <div className="grid gap-4 sm:grid-cols-2">
            <Field label="Start date">
              <Input type="date" value={form.startDate} onChange={set("startDate")} />
            </Field>
            <Field label="Due date" error={datesValid ? fieldErrors.dueDate : "Due date can't be before the start date"}>
              <Input type="date" value={form.dueDate} onChange={set("dueDate")} invalid={!datesValid} />
            </Field>
          </div>
          <Field label="Description" error={fieldErrors.description}>
            <Textarea value={form.description} onChange={set("description")} />
          </Field>
        </fieldset>
      </form>
    </Sheet>
  );
}
