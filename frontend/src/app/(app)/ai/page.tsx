"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { AlertTriangle, Check, Sparkles, X } from "lucide-react";
import Link from "next/link";
import { useState, type FormEvent } from "react";
import { Badge, type Tone } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardHeader } from "@/components/ui/card";
import { EmptyState, ErrorState } from "@/components/ui/empty-state";
import { Field, Textarea } from "@/components/ui/field";
import { PageHeader } from "@/components/ui/page-header";
import { Skeleton } from "@/components/ui/skeleton";
import { useToast } from "@/components/ui/toast";
import { api, describeError } from "@/lib/api";
import { useAuth, useMe } from "@/lib/auth";
import { enumLabel, formatDate, formatRelative } from "@/lib/format";
import { keys, orgScope } from "@/lib/queries";
import type { AiAction, AiActionStatus, AiRequest, AiStatus, PageResponse } from "@/lib/types";

const MAX_PROMPT = 4000;
const EXAMPLES = ["Which invoices are overdue, and what should we do about them?", "Summarise where our active projects stand.", "Which tasks are overdue? Suggest follow-ups."];

const ACTION_TONE: Record<AiActionStatus, Tone> = { PENDING: "accent", APPROVED: "neutral", EXECUTED: "success", REJECTED: "neutral", FAILED: "danger" };

export default function AiWorkspacePage() {
  const me = useMe();
  const org = me.organization.id;
  const { can } = useAuth();
  const canWrite = can("MEMBER");
  const [page, setPage] = useState(0);
  const [prompt, setPrompt] = useState("");
  const [askError, setAskError] = useState<string | null>(null);
  const queryClient = useQueryClient();

  const status = useQuery({ queryKey: keys.aiStatus(org), queryFn: () => api.get<AiStatus>("/api/ai/status") });
  const history = useQuery({
    queryKey: keys.aiRequests(org, page),
    queryFn: ({ signal }) => api.get<PageResponse<AiRequest>>("/api/ai/requests", { page, size: 10 }, signal),
    placeholderData: (previous) => previous,
  });

  const ask = useMutation({
    mutationFn: (text: string) => api.post<AiRequest>("/api/ai/requests", { prompt: text }),
    onSuccess: () => {
      setPrompt("");
      setAskError(null);
      setPage(0);
      return queryClient.invalidateQueries({ queryKey: orgScope(org) });
    },
    onError: (error) => {
      setAskError(describeError(error));
      // a failed call is still recorded (and counted), so refresh history and usage
      void queryClient.invalidateQueries({ queryKey: orgScope(org) });
    },
  });

  const configured = status.data?.configured ?? false;
  const limitReached = status.data ? status.data.usedThisMonth >= status.data.monthlyLimit : false;
  const canAsk = canWrite && configured && !limitReached;

  function submit(event: FormEvent) {
    event.preventDefault();
    if (!prompt.trim() || ask.isPending) return;
    setAskError(null);
    ask.mutate(prompt.trim());
  }

  return (
    <>
      <PageHeader
        title="AI Workspace"
        description="Ask about your data. The assistant can only suggest tasks: nothing is created until a person approves it."
      />

      {status.isSuccess && !status.data.configured ? (
        <div className="mb-4 flex items-start gap-2 rounded-md bg-warning-soft px-3 py-2 text-[13px] text-warning" role="note">
          <AlertTriangle className="mt-0.5 size-4 shrink-0" aria-hidden />
          <span>The AI workspace isn&apos;t configured on this server. An administrator needs to set an API key (see the setup guide). Existing history stays visible.</span>
        </div>
      ) : null}

      <Card className="mb-6">
        <form onSubmit={submit} className="grid gap-3 p-4" noValidate>
          <Field label="Your request" hint={canWrite ? "Your organization's projects, overdue invoices and tasks are shared with the model to answer. Requests and answers are visible to everyone in the organization." : "Your role can read the history but not send requests."}>
            <Textarea
              value={prompt}
              onChange={(e) => setPrompt(e.target.value)}
              maxLength={MAX_PROMPT}
              rows={3}
              disabled={!canAsk || ask.isPending}
              placeholder={configured ? "e.g. Which invoices are overdue?" : "Not available until the server has an API key"}
            />
          </Field>
          {askError ? (
            <p className="text-xs text-danger" role="alert">
              {askError}
            </p>
          ) : null}
          <div className="flex flex-wrap items-center gap-2">
            <Button type="submit" variant="primary" loading={ask.isPending} disabled={!canAsk || !prompt.trim()} icon={<Sparkles className="size-3.5" />}>
              {ask.isPending ? "Thinking…" : "Ask"}
            </Button>
            {canAsk
              ? EXAMPLES.map((example) => (
                  <button key={example} type="button" onClick={() => setPrompt(example)} disabled={ask.isPending} className="rounded-full border border-border px-2.5 py-1 text-xs text-fg-muted hover:bg-surface-2 hover:text-fg disabled:opacity-50">
                    {example}
                  </button>
                ))
              : null}
            {status.data ? (
              <span className="ml-auto text-xs text-fg-subtle tabular-nums">
                {status.data.usedThisMonth} of {status.data.monthlyLimit} requests used this month{limitReached ? " · limit reached" : ""}
              </span>
            ) : null}
          </div>
        </form>
      </Card>

      {history.isPending ? (
        <div className="grid gap-3" aria-busy="true" aria-label="Loading history">
          <Skeleton className="h-32" />
          <Skeleton className="h-32" />
        </div>
      ) : history.isError ? (
        <Card>
          <ErrorState message={describeError(history.error)} onRetry={() => void history.refetch()} />
        </Card>
      ) : history.data.items.length === 0 ? (
        <Card>
          <EmptyState icon={Sparkles} title="No questions yet" description="Ask something above. Answers and any proposed tasks appear here." />
        </Card>
      ) : (
        <div className="grid gap-4">
          {history.data.items.map((request) => (
            <RequestCard key={request.id} request={request} canWrite={canWrite} />
          ))}
          {history.data.totalPages > 1 ? (
            <div className="flex items-center justify-between text-xs text-fg-subtle">
              <span>
                Page {history.data.page + 1} of {history.data.totalPages}
              </span>
              <span className="flex gap-2">
                <Button size="sm" disabled={page === 0} onClick={() => setPage(page - 1)}>
                  Newer
                </Button>
                <Button size="sm" disabled={page + 1 >= history.data.totalPages} onClick={() => setPage(page + 1)}>
                  Older
                </Button>
              </span>
            </div>
          ) : null}
        </div>
      )}
    </>
  );
}

function RequestCard({ request, canWrite }: { request: AiRequest; canWrite: boolean }) {
  return (
    <Card>
      <CardHeader
        title={request.prompt}
        description={`${request.userName ?? "Someone"} · ${formatRelative(request.createdAt)}${request.status === "COMPLETED" ? ` · ${request.inputTokens + request.outputTokens} tokens` : ""}`}
      />
      <div className="grid gap-3 px-4 py-4">
        {request.status === "FAILED" ? (
          <p className="text-[13px] text-danger">This request failed{request.error ? `: ${request.error}` : "."}</p>
        ) : (
          <p className="text-[13px] leading-relaxed whitespace-pre-wrap text-fg">{request.reply}</p>
        )}
        {request.actions.length > 0 ? (
          <div className="grid gap-2">
            <p className="text-xs font-medium text-fg-subtle">Proposed tasks (need your approval)</p>
            {request.actions.map((action) => (
              <ActionRow key={action.id} action={action} canWrite={canWrite} />
            ))}
          </div>
        ) : null}
      </div>
    </Card>
  );
}

function ActionRow({ action, canWrite }: { action: AiAction; canWrite: boolean }) {
  const org = useMe().organization.id;
  const toast = useToast();
  const queryClient = useQueryClient();

  const decide = useMutation({
    mutationFn: (decision: "approve" | "reject") => api.post<AiAction>(`/api/ai/actions/${action.id}/${decision}`),
    onSuccess: (updated) => {
      toast.success(updated.status === "EXECUTED" ? "Task created" : "Proposal rejected");
      return queryClient.invalidateQueries({ queryKey: orgScope(org) });
    },
    onError: (error) => {
      toast.error(describeError(error));
      // the proposal may have been decided by someone else or failed: show its real state
      void queryClient.invalidateQueries({ queryKey: orgScope(org) });
    },
  });

  return (
    <div className="rounded-md border border-border bg-surface px-3 py-2.5">
      <div className="flex flex-wrap items-start justify-between gap-2">
        <div className="min-w-0">
          <p className="text-[13px] font-medium text-fg">{action.title}</p>
          <p className="text-xs text-fg-subtle">
            {action.projectName ?? "Project removed"} · {enumLabel(action.priority)} priority{action.dueDate ? ` · due ${formatDate(action.dueDate)}` : ""}
          </p>
        </div>
        <Badge tone={ACTION_TONE[action.status]}>{action.status === "EXECUTED" ? "Task created" : enumLabel(action.status)}</Badge>
      </div>
      {action.description ? <p className="mt-1.5 text-xs text-fg-muted">{action.description}</p> : null}
      {action.reason ? <p className="mt-1 text-xs text-fg-subtle">Why: {action.reason}</p> : null}
      {action.error ? <p className="mt-1 text-xs text-danger">{action.error}</p> : null}
      {action.status === "PENDING" && canWrite ? (
        <div className="mt-2.5 flex gap-2">
          <Button size="sm" variant="primary" icon={<Check className="size-3.5" />} loading={decide.isPending && decide.variables === "approve"} disabled={decide.isPending} onClick={() => decide.mutate("approve")}>
            Approve
          </Button>
          <Button size="sm" icon={<X className="size-3.5" />} loading={decide.isPending && decide.variables === "reject"} disabled={decide.isPending} onClick={() => decide.mutate("reject")}>
            Reject
          </Button>
        </div>
      ) : null}
      {action.status !== "PENDING" && action.decidedByName ? (
        <p className="mt-1.5 text-xs text-fg-subtle">
          {action.status === "REJECTED" ? "Rejected" : "Approved"} by {action.decidedByName}
          {action.status === "EXECUTED" && action.projectId ? (
            <>
              {" · "}
              <Link href={`/tasks?project=${action.projectId}`} className="text-accent-text hover:underline">
                View tasks
              </Link>
            </>
          ) : null}
        </p>
      ) : null}
    </div>
  );
}
