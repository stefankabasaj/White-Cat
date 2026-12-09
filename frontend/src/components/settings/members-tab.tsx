"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Check, Copy } from "lucide-react";
import { useRouter } from "next/navigation";
import { useState, type FormEvent } from "react";
import { Avatar } from "@/components/ui/avatar";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardHeader } from "@/components/ui/card";
import { ConfirmDialog } from "@/components/ui/dialog";
import { ErrorState } from "@/components/ui/empty-state";
import { Field, Input, Select } from "@/components/ui/field";
import { Skeleton } from "@/components/ui/skeleton";
import { useToast } from "@/components/ui/toast";
import { ApiError, api, describeError, refreshSession } from "@/lib/api";
import { useAuth, useMe } from "@/lib/auth";
import { formatDate } from "@/lib/format";
import { keys } from "@/lib/queries";
import { ROLE_ORDER, type CreatedInvitation, type Invitation, type Member, type PasswordResetLink, type Role } from "@/lib/types";

const formatRelativeFuture = (iso: string) => {
  const minutes = Math.max(1, Math.round((new Date(iso).getTime() - Date.now()) / 60000));
  return minutes < 90 ? `in ${minutes} min` : `in ${Math.round(minutes / 60)} h`;
};
const roleLabel = (role: Role) => role.charAt(0) + role.slice(1).toLowerCase();

export function MembersTab() {
  const { can } = useAuth();
  const isAdmin = can("ADMIN");
  return (
    <div className="grid gap-6">
      <MemberList isAdmin={isAdmin} />
      {isAdmin ? <InviteSection /> : null}
    </div>
  );
}

function MemberList({ isAdmin }: { isAdmin: boolean }) {
  const me = useMe();
  const org = me.organization.id;
  const toast = useToast();
  const queryClient = useQueryClient();
  const router = useRouter();
  const [removing, setRemoving] = useState<Member | null>(null);
  const [issued, setIssued] = useState<{ member: Member; reset: PasswordResetLink } | null>(null);
  const [copied, setCopied] = useState(false);

  const members = useQuery({ queryKey: keys.members(org), queryFn: () => api.get<Member[]>("/api/organization/members") });

  const invalidate = () => queryClient.invalidateQueries({ queryKey: [org] });

  const changeRole = useMutation({
    mutationFn: ({ userId, role }: { userId: string; role: Role }) => api.patch<Member>(`/api/organization/members/${userId}`, { role }),
    onSuccess: () => {
      toast.success("Role updated");
      return invalidate();
    },
    onError: (error) => toast.error(describeError(error)),
  });

  const remove = useMutation({
    mutationFn: (userId: string) => api.delete(`/api/organization/members/${userId}`),
    onSuccess: () => {
      toast.success("Member removed");
      return invalidate();
    },
    onError: (error) => toast.error(describeError(error)),
  });

  const issueReset = useMutation({
    mutationFn: (member: Member) => api.post<PasswordResetLink>(`/api/organization/members/${member.userId}/password-reset`, {}).then((reset) => ({ member, reset })),
    onSuccess: (result) => {
      setIssued(result);
      setCopied(false);
    },
    onError: (error) => toast.error(describeError(error)),
  });

  async function copy(url: string) {
    try {
      await navigator.clipboard.writeText(url);
      setCopied(true);
    } catch {
      toast.error("Couldn't copy. Select the link and copy it manually.");
    }
  }

  return (
    <Card>
      <CardHeader title="Members" description="Everyone with access to this organization." />
      {members.isPending ? (
        <div className="grid gap-3 p-4">
          <Skeleton className="h-8" />
          <Skeleton className="h-8" />
        </div>
      ) : members.isError ? (
        <ErrorState message={describeError(members.error)} onRetry={() => void members.refetch()} />
      ) : (
        <ul className="divide-y divide-border">
          {members.data.map((member) => {
            const self = member.userId === me.user.id;
            return (
              <li key={member.userId} className="flex flex-wrap items-center gap-3 px-4 py-3">
                <Avatar name={member.fullName} />
                <div className="min-w-0 flex-1">
                  <p className="truncate text-[13px] font-medium text-fg">
                    {member.fullName} {self ? <span className="text-fg-subtle">(you)</span> : null}
                  </p>
                  <p className="truncate text-xs text-fg-subtle">{member.email}</p>
                </div>
                {isAdmin && !self ? (
                  <Select
                    className="w-28"
                    aria-label={`Role for ${member.fullName}`}
                    value={member.role}
                    disabled={changeRole.isPending}
                    onChange={(e) => changeRole.mutate({ userId: member.userId, role: e.target.value as Role })}
                  >
                    {[...ROLE_ORDER].reverse().map((role) => (
                      <option key={role} value={role}>
                        {roleLabel(role)}
                      </option>
                    ))}
                  </Select>
                ) : (
                  <Badge>{roleLabel(member.role)}</Badge>
                )}
                {isAdmin && !self && ROLE_ORDER.indexOf(member.role) < ROLE_ORDER.indexOf(me.role) ? (
                  <Button variant="ghost" size="sm" loading={issueReset.isPending && issueReset.variables?.userId === member.userId} onClick={() => issueReset.mutate(member)}>
                    Reset password
                  </Button>
                ) : null}
                {isAdmin && !self ? (
                  <Button variant="ghost" size="sm" onClick={() => setRemoving(member)} className="text-danger hover:text-danger">
                    Remove
                  </Button>
                ) : null}
                {self && member.role !== "OWNER" ? (
                  <Button variant="ghost" size="sm" onClick={() => setRemoving(member)}>
                    Leave
                  </Button>
                ) : null}
              </li>
            );
          })}
        </ul>
      )}
      {issued ? (
        <div className="m-4 rounded-md border border-border bg-surface p-3 text-[13px]" role="status">
          <p className="font-medium text-fg">Password reset link for {issued.member.fullName}</p>
          <p className="mt-0.5 text-xs text-fg-subtle">
            Shown once. Share it with them yourself; it works once and expires {formatRelativeFuture(issued.reset.expiresAt)}. Using it signs them out on all devices within 15 minutes.
          </p>
          <div className="mt-2 flex items-center gap-2">
            <Input readOnly value={issued.reset.resetUrl} onFocus={(e) => e.currentTarget.select()} aria-label="Password reset link" />
            <Button onClick={() => void copy(issued.reset.resetUrl)} icon={copied ? <Check className="size-3.5" /> : <Copy className="size-3.5" />}>
              {copied ? "Copied" : "Copy"}
            </Button>
            <Button variant="ghost" onClick={() => setIssued(null)}>
              Dismiss
            </Button>
          </div>
        </div>
      ) : null}
      <ConfirmDialog
        open={removing !== null}
        onClose={() => setRemoving(null)}
        title={removing?.userId === me.user.id ? "Leave organization?" : "Remove member?"}
        description={
          removing?.userId === me.user.id
            ? "You will lose access to this organization immediately."
            : `${removing?.fullName ?? ""} will lose access immediately.`
        }
        confirmLabel={removing?.userId === me.user.id ? "Leave" : "Remove"}
        destructive
        onConfirm={async () => {
          if (!removing) return;
          const leaving = removing.userId === me.user.id;
          await remove.mutateAsync(removing.userId).catch(() => undefined);
          if (leaving) {
            // re-establish the session on another membership (or sign out if none is left)
            await refreshSession();
            router.push("/dashboard");
          }
        }}
      />
    </Card>
  );
}

function InviteSection() {
  const org = useMe().organization.id;
  const toast = useToast();
  const queryClient = useQueryClient();
  const [email, setEmail] = useState("");
  const [role, setRole] = useState<Role>("MEMBER");
  const [error, setError] = useState<string | null>(null);
  const [created, setCreated] = useState<CreatedInvitation | null>(null);
  const [copied, setCopied] = useState(false);

  const invitations = useQuery({
    queryKey: keys.invitations(org),
    queryFn: () => api.get<Invitation[]>("/api/organization/invitations"),
  });

  const invite = useMutation({
    mutationFn: () => api.post<CreatedInvitation>("/api/organization/invitations", { email: email.trim(), role }),
    onSuccess: (result) => {
      setCreated(result);
      setCopied(false);
      setEmail("");
      setError(null);
      return queryClient.invalidateQueries({ queryKey: [org] });
    },
    onError: (err) => setError(err instanceof ApiError ? (err.fieldErrors.email ?? err.message) : describeError(err)),
  });

  const revoke = useMutation({
    mutationFn: (id: string) => api.delete(`/api/organization/invitations/${id}`),
    onSuccess: () => {
      toast.success("Invitation revoked");
      return queryClient.invalidateQueries({ queryKey: [org] });
    },
    onError: (err) => toast.error(describeError(err)),
  });

  async function copy(url: string) {
    try {
      await navigator.clipboard.writeText(url);
      setCopied(true);
    } catch {
      toast.error("Couldn't copy. Select the link and copy it manually.");
    }
  }

  return (
    <Card>
      <CardHeader title="Invite people" description="Email delivery isn't built yet. Share the generated link with the invitee yourself." />
      <div className="grid gap-4 p-4">
        <form
          className="flex flex-wrap items-end gap-3"
          onSubmit={(event: FormEvent) => {
            event.preventDefault();
            setError(null);
            invite.mutate();
          }}
        >
          <Field label="Email" className="min-w-56 flex-1" error={error ?? undefined}>
            <Input type="email" value={email} onChange={(e) => setEmail(e.target.value)} invalid={!!error} />
          </Field>
          <Field label="Role" className="w-32">
            <Select value={role} onChange={(e) => setRole(e.target.value as Role)}>
              <option value="ADMIN">Admin</option>
              <option value="MEMBER">Member</option>
              <option value="VIEWER">Viewer</option>
            </Select>
          </Field>
          <Button type="submit" variant="primary" loading={invite.isPending} disabled={!email.trim()}>
            Create invitation
          </Button>
        </form>

        {created ? (
          <div className="rounded-md border border-border bg-surface p-3 text-[13px]">
            <p className="font-medium text-fg">Invitation link for {created.invitation.email}</p>
            <p className="mt-0.5 text-xs text-fg-subtle">Shown once. It expires on {formatDate(created.invitation.expiresAt)}.</p>
            <div className="mt-2 flex items-center gap-2">
              <Input readOnly value={created.acceptUrl} onFocus={(e) => e.currentTarget.select()} aria-label="Invitation link" />
              <Button onClick={() => void copy(created.acceptUrl)} icon={copied ? <Check className="size-3.5" /> : <Copy className="size-3.5" />}>
                {copied ? "Copied" : "Copy"}
              </Button>
            </div>
          </div>
        ) : null}

        {invitations.isPending ? (
          <Skeleton className="h-8" />
        ) : invitations.isError ? (
          <ErrorState message={describeError(invitations.error)} onRetry={() => void invitations.refetch()} />
        ) : invitations.data.length === 0 ? (
          <p className="text-[13px] text-fg-subtle">No open invitations.</p>
        ) : (
          <ul className="divide-y divide-border rounded-md border border-border">
            {invitations.data.map((invitation) => (
              <li key={invitation.id} className="flex items-center gap-3 px-3 py-2.5 text-[13px]">
                <span className="min-w-0 flex-1 truncate text-fg">{invitation.email}</span>
                <Badge>{roleLabel(invitation.role)}</Badge>
                <Badge tone={invitation.status === "PENDING" ? "accent" : "warning"}>{invitation.status.toLowerCase()}</Badge>
                <Button variant="ghost" size="sm" loading={revoke.isPending && revoke.variables === invitation.id} onClick={() => revoke.mutate(invitation.id)}>
                  Revoke
                </Button>
              </li>
            ))}
          </ul>
        )}
      </div>
    </Card>
  );
}
