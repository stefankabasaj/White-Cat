"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ListChecks, Plus } from "lucide-react";
import { useRouter, useSearchParams } from "next/navigation";
import { Suspense, useState, type FormEvent } from "react";
import { Badge, ExampleBadge, type Tone } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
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
import { useMemberOptions, useProjectOptions } from "@/lib/crm-hooks";
import { enumLabel, formatDate, isOverdue } from "@/lib/format";
import { keys, orgScope } from "@/lib/queries";
import { TASK_PRIORITIES, TASK_STATUSES, type PageResponse, type Task, type TaskInput, type TaskPriority, type TaskStatus } from "@/lib/types";

const PRIORITY_TONE: Record<TaskPriority, Tone> = { HIGH: "danger", MEDIUM: "neutral", LOW: "neutral" };
const BOARD_LIMIT = 100;

export default function TasksPage() {
  return (
    <Suspense fallback={<Skeleton className="h-64 w-full" />}>
      <Tasks />
    </Suspense>
  );
}

function Tasks() {
  const org = useMe().organization.id;
  const { can } = useAuth();
  const canWrite = can("MEMBER");
  const router = useRouter();
  const projectFilter = useSearchParams().get("project") ?? "";
  const [q, setQ] = useState("");
  const [priority, setPriority] = useState("");
  const [editing, setEditing] = useState<Task | "new" | null>(null);
  const [deleting, setDeleting] = useState<Task | null>(null);
  const [dragOver, setDragOver] = useState<TaskStatus | null>(null);
  const toast = useToast();
  const queryClient = useQueryClient();
  const projects = useProjectOptions();

  const params = { q, projectId: projectFilter, priority, size: BOARD_LIMIT, sort: "dueDate", dir: "asc" };
  const query = useQuery({
    queryKey: keys.tasks(org, params),
    queryFn: ({ signal }) => api.get<PageResponse<Task>>("/api/tasks", params, signal),
    placeholderData: (previous) => previous,
  });

  const move = useMutation({
    mutationFn: ({ id, status }: { id: string; status: TaskStatus }) => api.patch<Task>(`/api/tasks/${id}/status`, { status }),
    onMutate: async ({ id, status }) => {
      await queryClient.cancelQueries({ queryKey: keys.tasks(org, params) });
      const previous = queryClient.getQueryData<PageResponse<Task>>(keys.tasks(org, params));
      if (previous) {
        queryClient.setQueryData<PageResponse<Task>>(keys.tasks(org, params), {
          ...previous,
          items: previous.items.map((task) => (task.id === id ? { ...task, status } : task)),
        });
      }
      return { previous };
    },
    onError: (error, _vars, context) => {
      if (context?.previous) queryClient.setQueryData(keys.tasks(org, params), context.previous);
      toast.error(describeError(error));
    },
    onSettled: () => queryClient.invalidateQueries({ queryKey: orgScope(org) }),
  });

  const remove = useMutation({
    mutationFn: (id: string) => api.delete(`/api/tasks/${id}`),
    onSuccess: () => {
      toast.success("Task deleted");
      return queryClient.invalidateQueries({ queryKey: orgScope(org) });
    },
    onError: (error) => toast.error(describeError(error)),
  });

  const noProjects = projects.data !== undefined && projects.data.length === 0;
  const filtered = Boolean(q || priority || projectFilter);
  const tasks = query.data?.items ?? [];

  return (
    <>
      <PageHeader
        title="Tasks"
        description="Everything in flight across your projects."
        actions={
          canWrite && !noProjects ? (
            <Button variant="primary" icon={<Plus className="size-3.5" />} onClick={() => setEditing("new")}>
              New task
            </Button>
          ) : null
        }
      />
      <div className="mb-4 flex flex-wrap items-center gap-2">
        <SearchInput className="w-full sm:w-64" value={q} onChange={setQ} placeholder="Search tasks" />
        <Select
          className="w-48"
          value={projectFilter}
          onChange={(e) => router.replace(e.target.value ? `/tasks?project=${e.target.value}` : "/tasks")}
          aria-label="Filter by project"
        >
          <option value="">All projects</option>
          {projects.data?.map((project) => (
            <option key={project.id} value={project.id}>
              {project.name}
            </option>
          ))}
        </Select>
        <Select className="w-36" value={priority} onChange={(e) => setPriority(e.target.value)} aria-label="Filter by priority">
          <option value="">Any priority</option>
          {TASK_PRIORITIES.map((p) => (
            <option key={p} value={p}>
              {enumLabel(p)}
            </option>
          ))}
        </Select>
      </div>

      {noProjects ? (
        <div className="rounded-lg border border-border">
          <EmptyState icon={ListChecks} title="Create a project first" description="Tasks live inside projects." />
        </div>
      ) : query.isPending ? (
        <div className="flex gap-3 overflow-x-auto" aria-busy="true" aria-label="Loading tasks">
          {Array.from({ length: 4 }, (_, index) => (
            <Skeleton key={index} className="h-64 w-72 shrink-0" />
          ))}
        </div>
      ) : query.isError ? (
        <div className="rounded-lg border border-border">
          <ErrorState message={describeError(query.error)} onRetry={() => void query.refetch()} />
        </div>
      ) : tasks.length === 0 ? (
        <div className="rounded-lg border border-border">
          <EmptyState
            icon={ListChecks}
            title={filtered ? "No tasks match your filters" : "No tasks yet"}
            description={filtered ? "Try a different search or clear a filter." : "Add the first task to a project."}
            action={!filtered && canWrite ? <Button variant="primary" onClick={() => setEditing("new")}>New task</Button> : null}
          />
        </div>
      ) : (
        <>
          <div className="-mx-4 flex gap-3 overflow-x-auto px-4 pb-4 md:mx-0 md:px-0">
            {TASK_STATUSES.map((status) => {
              const column = tasks.filter((task) => task.status === status);
              return (
                <section
                  key={status}
                  aria-label={enumLabel(status)}
                  onDragOver={canWrite ? (e) => { e.preventDefault(); setDragOver(status); } : undefined}
                  onDragLeave={() => setDragOver((current) => (current === status ? null : current))}
                  onDrop={
                    canWrite
                      ? (e) => {
                          e.preventDefault();
                          setDragOver(null);
                          const id = e.dataTransfer.getData("text/plain");
                          const task = tasks.find((t) => t.id === id);
                          if (task && task.status !== status) move.mutate({ id, status });
                        }
                      : undefined
                  }
                  className={cn(
                    "flex max-h-[calc(100dvh-16rem)] w-72 shrink-0 flex-col rounded-lg border bg-surface",
                    dragOver === status ? "border-accent" : "border-border",
                  )}
                >
                  <header className="flex items-center gap-2 border-b border-border px-3 py-2.5">
                    <h2 className="text-[13px] font-medium text-fg">{enumLabel(status)}</h2>
                    <Badge tone={status === "DONE" ? "success" : "neutral"}>{column.length}</Badge>
                  </header>
                  <ul className="flex-1 space-y-2 overflow-y-auto p-2">
                    {column.length === 0 ? <li className="px-2 py-6 text-center text-xs text-fg-subtle">No tasks</li> : null}
                    {column.map((task) => (
                      <li key={task.id}>
                        <button
                          type="button"
                          draggable={canWrite}
                          onDragStart={(e) => e.dataTransfer.setData("text/plain", task.id)}
                          onClick={() => setEditing(task)}
                          className="w-full rounded-md border border-border bg-bg p-3 text-left hover:border-border-strong"
                        >
                          <span className="flex items-start justify-between gap-2">
                            <span className={cn("text-[13px] font-medium", task.status === "DONE" ? "text-fg-subtle line-through" : "text-fg")}>
                              {task.title}
                            </span>
                            {task.demo ? <ExampleBadge /> : null}
                          </span>
                          <span className="mt-0.5 block truncate text-xs text-fg-subtle">{task.projectName ?? "—"}</span>
                          <span className="mt-2 flex items-center justify-between gap-2 text-xs">
                            <span className="flex items-center gap-1.5">
                              <Badge tone={PRIORITY_TONE[task.priority]}>{enumLabel(task.priority)}</Badge>
                              {task.assigneeName ? <span className="max-w-24 truncate text-fg-subtle">{task.assigneeName}</span> : null}
                            </span>
                            {task.dueDate ? (
                              <span className={task.status !== "DONE" && isOverdue(task.dueDate) ? "text-danger" : "text-fg-subtle"}>
                                {formatDate(task.dueDate)}
                              </span>
                            ) : null}
                          </span>
                        </button>
                      </li>
                    ))}
                  </ul>
                </section>
              );
            })}
          </div>
          {query.data && query.data.totalItems > BOARD_LIMIT ? (
            <p className="text-xs text-fg-subtle">
              Showing the first {BOARD_LIMIT} of {query.data.totalItems} tasks. Narrow the filters to see the rest.
            </p>
          ) : null}
        </>
      )}

      <TaskSheet
        key={editing === null ? "closed" : editing === "new" ? "new" : editing.id}
        task={editing}
        defaultProjectId={projectFilter}
        canWrite={canWrite}
        canDelete={can("ADMIN")}
        onClose={() => setEditing(null)}
        onDelete={(t) => {
          setEditing(null);
          setDeleting(t);
        }}
      />
      <ConfirmDialog
        open={deleting !== null}
        onClose={() => setDeleting(null)}
        title="Delete task?"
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

function TaskSheet({
  task,
  defaultProjectId,
  canWrite,
  canDelete,
  onClose,
  onDelete,
}: {
  task: Task | "new" | null;
  defaultProjectId: string;
  canWrite: boolean;
  canDelete: boolean;
  onClose: () => void;
  onDelete: (task: Task) => void;
}) {
  const org = useMe().organization.id;
  const existing = task && task !== "new" ? task : null;
  const projects = useProjectOptions();
  const members = useMemberOptions();
  const [form, setForm] = useState({
    projectId: existing?.projectId ?? defaultProjectId,
    title: existing?.title ?? "",
    description: existing?.description ?? "",
    status: (existing?.status ?? "TODO") as TaskStatus,
    priority: (existing?.priority ?? "MEDIUM") as TaskPriority,
    assigneeId: existing?.assigneeId ?? "",
    dueDate: existing?.dueDate ?? "",
  });
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const toast = useToast();
  const queryClient = useQueryClient();

  const save = useMutation({
    mutationFn: (input: TaskInput) =>
      existing ? api.put<Task>(`/api/tasks/${existing.id}`, input) : api.post<Task>("/api/tasks", input),
    onSuccess: () => {
      toast.success(existing ? "Task updated" : "Task created");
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
    save.mutate({
      projectId: form.projectId,
      title: form.title.trim(),
      description: form.description.trim() || null,
      status: form.status,
      priority: form.priority,
      assigneeId: form.assigneeId || null,
      dueDate: form.dueDate || null,
    });
  }

  return (
    <Sheet
      open={task !== null}
      onClose={onClose}
      title={existing ? (canWrite ? "Edit task" : "Task") : "New task"}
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
              <Button type="submit" form="task-form" variant="primary" loading={save.isPending} disabled={!form.title.trim() || !form.projectId}>
                {existing ? "Save changes" : "Create task"}
              </Button>
            ) : null}
          </div>
        </div>
      }
    >
      <form id="task-form" onSubmit={submit} className="grid gap-4" noValidate>
        <fieldset disabled={!canWrite} className="grid gap-4">
          <Field label="Title" required error={fieldErrors.title}>
            <Input value={form.title} onChange={set("title")} invalid={!!fieldErrors.title} autoFocus />
          </Field>
          <Field label="Project" required hint={existing ? "A task can't move to another project." : undefined} error={fieldErrors.projectId}>
            <Select value={form.projectId} onChange={set("projectId")} disabled={existing !== null}>
              <option value="" disabled>
                Choose a project
              </option>
              {projects.data?.map((project) => (
                <option key={project.id} value={project.id}>
                  {project.name}
                </option>
              ))}
            </Select>
          </Field>
          <div className="grid gap-4 sm:grid-cols-2">
            <Field label="Status">
              <Select value={form.status} onChange={set("status")}>
                {TASK_STATUSES.map((status) => (
                  <option key={status} value={status}>
                    {enumLabel(status)}
                  </option>
                ))}
              </Select>
            </Field>
            <Field label="Priority">
              <Select value={form.priority} onChange={set("priority")}>
                {TASK_PRIORITIES.map((priority) => (
                  <option key={priority} value={priority}>
                    {enumLabel(priority)}
                  </option>
                ))}
              </Select>
            </Field>
          </div>
          <Field label="Assignee">
            <Select value={form.assigneeId} onChange={set("assigneeId")}>
              <option value="">Unassigned</option>
              {members.data?.map((member) => (
                <option key={member.userId} value={member.userId}>
                  {member.fullName}
                </option>
              ))}
            </Select>
          </Field>
          <Field label="Due date">
            <Input type="date" value={form.dueDate} onChange={set("dueDate")} />
          </Field>
          <Field label="Description" error={fieldErrors.description}>
            <Textarea value={form.description} onChange={set("description")} />
          </Field>
        </fieldset>
      </form>
    </Sheet>
  );
}
