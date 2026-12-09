"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Pencil, Play, Plus, Workflow } from "lucide-react";
import { useState, type FormEvent } from "react";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card } from "@/components/ui/card";
import { ConfirmDialog, Sheet } from "@/components/ui/dialog";
import { EmptyState, ErrorState } from "@/components/ui/empty-state";
import { Field, Input, Select } from "@/components/ui/field";
import { PageHeader } from "@/components/ui/page-header";
import { Skeleton } from "@/components/ui/skeleton";
import { useToast } from "@/components/ui/toast";
import { ApiError, api, describeError } from "@/lib/api";
import { useAuth, useMe } from "@/lib/auth";
import { useProjectOptions } from "@/lib/crm-hooks";
import { enumLabel, formatRelative } from "@/lib/format";
import { keys, orgScope } from "@/lib/queries";
import type { AutomationRule, AutomationRuleInput, AutomationRun, AutomationRunResult, PageResponse } from "@/lib/types";

const PRIORITIES = ["LOW", "MEDIUM", "HIGH"] as const;

function toInput(rule: AutomationRule, patch: Partial<AutomationRuleInput> = {}): AutomationRuleInput {
  return {
    name: rule.name,
    enabled: rule.enabled,
    minDaysOverdue: rule.minDaysOverdue,
    projectId: rule.projectId ?? "",
    taskTitle: rule.taskTitle,
    taskPriority: rule.taskPriority,
    ...patch,
  };
}

export default function AutomationsPage() {
  const org = useMe().organization.id;
  const { can } = useAuth();
  const canManage = can("ADMIN");
  const [editing, setEditing] = useState<AutomationRule | "new" | null>(null);
  const [deleting, setDeleting] = useState<AutomationRule | null>(null);
  const [runPage, setRunPage] = useState(0);
  const toast = useToast();
  const queryClient = useQueryClient();

  const rules = useQuery({
    queryKey: keys.automations(org),
    queryFn: ({ signal }) => api.get<AutomationRule[]>("/api/automations", undefined, signal),
  });
  const runs = useQuery({
    queryKey: keys.automationRuns(org, runPage),
    queryFn: ({ signal }) => api.get<PageResponse<AutomationRun>>("/api/automations/runs", { page: runPage, size: 10 }, signal),
    placeholderData: (previous) => previous,
  });

  const refresh = () => queryClient.invalidateQueries({ queryKey: orgScope(org) });

  const runNow = useMutation({
    mutationFn: () => api.post<AutomationRunResult>("/api/automations/run", {}),
    onSuccess: (result) => {
      toast.success(
        result.tasksCreated === 0
          ? "Checked your rules: nothing new to do"
          : `Created ${result.tasksCreated} task${result.tasksCreated === 1 ? "" : "s"}`,
      );
      return refresh();
    },
    onError: (error) => toast.error(describeError(error)),
  });
  const toggle = useMutation({
    mutationFn: (rule: AutomationRule) => api.put<AutomationRule>(`/api/automations/${rule.id}`, toInput(rule, { enabled: !rule.enabled })),
    onSuccess: (rule) => {
      toast.success(rule.enabled ? "Automation turned on" : "Automation turned off");
      return refresh();
    },
    onError: (error) => toast.error(describeError(error)),
  });
  const remove = useMutation({
    mutationFn: (id: string) => api.delete(`/api/automations/${id}`),
    onSuccess: () => {
      toast.success("Automation deleted");
      return refresh();
    },
    onError: (error) => toast.error(describeError(error)),
  });

  return (
    <>
      <PageHeader
        title="Automations"
        description="Rules that create work for you. Each rule acts once per invoice, so nothing is ever duplicated."
        actions={
          canManage ? (
            <>
              <Button icon={<Play className="size-3.5" />} loading={runNow.isPending} onClick={() => runNow.mutate()}>
                Run now
              </Button>
              <Button variant="primary" icon={<Plus className="size-3.5" />} onClick={() => setEditing("new")}>
                New automation
              </Button>
            </>
          ) : null
        }
      />
      <p className="mb-4 text-xs text-fg-subtle">Rules are checked automatically every hour, and whenever an admin presses Run now.</p>

      {rules.isPending ? (
        <div className="grid gap-3" aria-busy="true" aria-label="Loading automations">
          <Skeleton className="h-24" />
          <Skeleton className="h-24" />
        </div>
      ) : rules.isError ? (
        <Card>
          <ErrorState message={describeError(rules.error)} onRetry={() => void rules.refetch()} />
        </Card>
      ) : rules.data.length === 0 ? (
        <Card>
          <EmptyState
            icon={Workflow}
            title="No automations yet"
            description="Example: when an invoice is 7 days overdue, create a follow-up task in your Retainer project."
            action={canManage ? <Button variant="primary" onClick={() => setEditing("new")}>New automation</Button> : null}
          />
        </Card>
      ) : (
        <ul className="grid gap-3" aria-label="Automations">
          {rules.data.map((rule) => (
            <li key={rule.id}>
              <Card className="flex flex-wrap items-start justify-between gap-3 p-4">
                <div className="min-w-0 flex-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="font-medium text-fg">{rule.name}</span>
                    {rule.paused ? <Badge tone="warning">Paused: project deleted</Badge> : rule.enabled ? <Badge tone="success">On</Badge> : <Badge>Off</Badge>}
                  </div>
                  <p className="mt-1 text-sm text-fg-muted">
                    When an invoice is {rule.minDaysOverdue === 0 ? "overdue" : `${rule.minDaysOverdue}+ days overdue`}, create a{" "}
                    {enumLabel(rule.taskPriority).toLowerCase()}-priority task “{rule.taskTitle}”
                    {rule.projectName ? ` in ${rule.projectName}` : ""}.
                  </p>
                  <p className="mt-1 text-xs text-fg-subtle">
                    {rule.runCount} task{rule.runCount === 1 ? "" : "s"} created so far
                  </p>
                </div>
                {canManage ? (
                  <div className="flex items-center gap-2">
                    <Button size="sm" loading={toggle.isPending && toggle.variables?.id === rule.id} disabled={rule.paused && !rule.enabled} onClick={() => toggle.mutate(rule)}>
                      {rule.enabled ? "Turn off" : "Turn on"}
                    </Button>
                    <Button size="sm" icon={<Pencil className="size-3.5" />} onClick={() => setEditing(rule)} aria-label={`Edit ${rule.name}`}>
                      Edit
                    </Button>
                  </div>
                ) : null}
              </Card>
            </li>
          ))}
        </ul>
      )}

      <h2 className="mb-2 mt-8 text-sm font-semibold text-fg">Recent activity</h2>
      {runs.isPending ? (
        <Skeleton className="h-24" />
      ) : runs.isError ? (
        <Card>
          <ErrorState message={describeError(runs.error)} onRetry={() => void runs.refetch()} />
        </Card>
      ) : runs.data.items.length === 0 ? (
        <Card>
          <EmptyState icon={Workflow} title="Nothing has run yet" description="Tasks created by your rules are listed here." />
        </Card>
      ) : (
        <Card>
          <ul className="divide-y divide-border" aria-label="Automation activity">
            {runs.data.items.map((run) => (
              <li key={run.id} className="flex flex-wrap items-center justify-between gap-2 px-4 py-3 text-sm">
                <span className="min-w-0">
                  <span className="font-medium text-fg">{run.taskTitle ?? `Invoice ${run.subjectLabel}`}</span>
                  <span className="ml-2 text-fg-subtle">
                    {run.ruleName} · {run.subjectLabel}
                  </span>
                </span>
                <span className="text-xs text-fg-subtle">{formatRelative(run.createdAt)}</span>
              </li>
            ))}
          </ul>
          {runs.data.totalPages > 1 ? (
            <div className="flex items-center justify-between border-t border-border px-4 py-2 text-xs text-fg-subtle">
              <span>
                Page {runs.data.page + 1} of {runs.data.totalPages}
              </span>
              <span className="flex gap-2">
                <Button size="sm" disabled={runPage === 0} onClick={() => setRunPage(runPage - 1)}>
                  Newer
                </Button>
                <Button size="sm" disabled={runPage + 1 >= runs.data.totalPages} onClick={() => setRunPage(runPage + 1)}>
                  Older
                </Button>
              </span>
            </div>
          ) : null}
        </Card>
      )}

      <RuleSheet
        key={editing === null ? "closed" : editing === "new" ? "new" : editing.id}
        rule={editing}
        onClose={() => setEditing(null)}
        onDelete={(rule) => {
          setEditing(null);
          setDeleting(rule);
        }}
      />
      <ConfirmDialog
        open={deleting !== null}
        onClose={() => setDeleting(null)}
        title="Delete automation?"
        description={`"${deleting?.name ?? ""}" will stop running. Tasks it already created are kept.`}
        confirmLabel="Delete"
        destructive
        onConfirm={async () => {
          if (deleting) await remove.mutateAsync(deleting.id).catch(() => undefined);
        }}
      />
    </>
  );
}

function RuleSheet({
  rule,
  onClose,
  onDelete,
}: {
  rule: AutomationRule | "new" | null;
  onClose: () => void;
  onDelete: (rule: AutomationRule) => void;
}) {
  const org = useMe().organization.id;
  const existing = rule && rule !== "new" ? rule : null;
  const projects = useProjectOptions();
  const [form, setForm] = useState({
    name: existing?.name ?? "",
    minDaysOverdue: String(existing?.minDaysOverdue ?? 7),
    projectId: existing?.projectId ?? "",
    taskTitle: existing?.taskTitle ?? "Follow up on {number} ({client})",
    taskPriority: existing?.taskPriority ?? "MEDIUM",
    enabled: existing?.enabled ?? true,
  });
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const toast = useToast();
  const queryClient = useQueryClient();

  const save = useMutation({
    mutationFn: (input: AutomationRuleInput) =>
      existing ? api.put<AutomationRule>(`/api/automations/${existing.id}`, input) : api.post<AutomationRule>("/api/automations", input),
    onSuccess: () => {
      toast.success(existing ? "Automation updated" : "Automation created");
      void queryClient.invalidateQueries({ queryKey: orgScope(org) });
      onClose();
    },
    onError: (error) => {
      if (error instanceof ApiError && Object.keys(error.fieldErrors).length) setFieldErrors(error.fieldErrors);
      else toast.error(describeError(error));
    },
  });

  const set = (key: "name" | "minDaysOverdue" | "projectId" | "taskTitle" | "taskPriority") => (e: React.ChangeEvent<HTMLInputElement | HTMLSelectElement>) =>
    setForm((current) => ({ ...current, [key]: e.target.value }));
  const days = Number(form.minDaysOverdue);
  const daysValid = form.minDaysOverdue !== "" && Number.isInteger(days) && days >= 0 && days <= 365;
  const valid = form.name.trim() !== "" && form.taskTitle.trim() !== "" && form.projectId !== "" && daysValid;

  function submit(event: FormEvent) {
    event.preventDefault();
    setFieldErrors({});
    save.mutate({
      name: form.name.trim(),
      enabled: form.enabled,
      minDaysOverdue: days,
      projectId: form.projectId,
      taskTitle: form.taskTitle.trim(),
      taskPriority: form.taskPriority as AutomationRuleInput["taskPriority"],
    });
  }

  return (
    <Sheet
      open={rule !== null}
      onClose={onClose}
      title={existing ? "Edit automation" : "New automation"}
      footer={
        <div className="flex items-center justify-between gap-2">
          {existing ? (
            <Button variant="ghost" onClick={() => onDelete(existing)} className="text-danger hover:text-danger">
              Delete
            </Button>
          ) : (
            <span />
          )}
          <div className="flex gap-2">
            <Button onClick={onClose}>Cancel</Button>
            <Button type="submit" form="automation-form" variant="primary" loading={save.isPending} disabled={!valid}>
              {existing ? "Save changes" : "Create automation"}
            </Button>
          </div>
        </div>
      }
    >
      <form id="automation-form" onSubmit={submit} className="grid gap-4" noValidate>
        <Field label="Name" required error={fieldErrors.name}>
          <Input value={form.name} onChange={set("name")} invalid={!!fieldErrors.name} autoFocus />
        </Field>
        <p className="text-xs text-fg-muted">Trigger: a sent invoice is past its due date.</p>
        <Field label="Days overdue before it fires" required error={fieldErrors.minDaysOverdue} hint="0 fires as soon as an invoice is overdue.">
          <Input type="number" min="0" max="365" step="1" inputMode="numeric" value={form.minDaysOverdue} onChange={set("minDaysOverdue")} invalid={!!fieldErrors.minDaysOverdue || (form.minDaysOverdue !== "" && !daysValid)} />
        </Field>
        <Field label="Create the task in project" required error={fieldErrors.projectId}>
          <Select value={form.projectId} onChange={set("projectId")}>
            <option value="">{existing?.paused ? "Choose a new project" : "Select a project"}</option>
            {projects.data?.map((project) => (
              <option key={project.id} value={project.id}>
                {project.name}
              </option>
            ))}
          </Select>
        </Field>
        <Field label="Task title" required error={fieldErrors.taskTitle} hint="Placeholders: {number}, {client}, {days}.">
          <Input value={form.taskTitle} onChange={set("taskTitle")} invalid={!!fieldErrors.taskTitle} />
        </Field>
        <Field label="Task priority">
          <Select value={form.taskPriority} onChange={set("taskPriority")}>
            {PRIORITIES.map((priority) => (
              <option key={priority} value={priority}>
                {enumLabel(priority)}
              </option>
            ))}
          </Select>
        </Field>
        <label className="flex items-center gap-2 text-sm text-fg">
          <input type="checkbox" checked={form.enabled} onChange={(e) => setForm((current) => ({ ...current, enabled: e.target.checked }))} className="size-4 accent-accent" />
          Turned on
        </label>
      </form>
    </Sheet>
  );
}
