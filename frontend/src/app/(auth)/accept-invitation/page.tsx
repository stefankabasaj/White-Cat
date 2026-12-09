"use client";

import { useQuery } from "@tanstack/react-query";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { Suspense, useEffect, useState, type FormEvent } from "react";
import { AuthCard, FormError } from "@/components/auth/auth-card";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Field, Input } from "@/components/ui/field";
import { Skeleton } from "@/components/ui/skeleton";
import { ApiError, describeError, request } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import type { InvitationLookup } from "@/lib/types";

export default function AcceptInvitationPage() {
  return (
    <Suspense fallback={<Skeleton className="h-64 w-full" />}>
      <AcceptInvitation />
    </Suspense>
  );
}

function AcceptInvitation() {
  const fromUrl = useSearchParams().get("token") ?? "";
  // The token arrives in the URL, is kept in memory, and is then removed from the address bar so it does not
  // linger in browser history, screenshots or copied links.
  const [kept, setKept] = useState(fromUrl);
  if (fromUrl && fromUrl !== kept) setKept(fromUrl);
  const token = fromUrl || kept;
  useEffect(() => {
    if (fromUrl) window.history.replaceState(window.history.state, "", window.location.pathname);
  }, [fromUrl]);
  const { acceptInvitation } = useAuth();
  const router = useRouter();
  const [fullName, setFullName] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const lookup = useQuery({
    queryKey: ["invitation-lookup", token],
    queryFn: () => request<InvitationLookup>("/api/auth/invitations/lookup", { query: { token }, auth: false }),
    enabled: token.length > 0,
    retry: false,
  });

  if (!token || (lookup.error instanceof ApiError && lookup.error.status === 404)) {
    return (
      <AuthCard title="Invitation not found" description="This link is invalid, expired or has already been used.">
        <Link href="/login" className="text-[13px] font-medium text-fg hover:underline">
          Go to sign in
        </Link>
      </AuthCard>
    );
  }
  if (lookup.isPending) return <Skeleton className="h-64 w-full" />;
  if (lookup.isError) {
    return (
      <AuthCard title="Couldn't load invitation" description={describeError(lookup.error)}>
        <Button onClick={() => void lookup.refetch()}>Try again</Button>
      </AuthCard>
    );
  }

  const invitation = lookup.data;

  async function submit(event: FormEvent) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await acceptInvitation({
        token,
        fullName: invitation.accountExists ? undefined : fullName.trim(),
        password,
      });
      router.replace("/dashboard");
    } catch (err) {
      setError(describeError(err));
      setBusy(false);
    }
  }

  return (
    <AuthCard
      title={`Join ${invitation.organizationName}`}
      description={
        invitation.accountExists
          ? "You already have an account. Enter your password to join."
          : "Create your account to join the team."
      }
    >
      <form onSubmit={submit} className="grid gap-4" noValidate>
        <FormError message={error} />
        <div className="flex items-center justify-between rounded-md border border-border bg-surface px-3 py-2 text-[13px]">
          <span className="truncate text-fg-muted">{invitation.email}</span>
          <Badge tone="accent">{invitation.role.toLowerCase()}</Badge>
        </div>
        {invitation.accountExists ? null : (
          <Field label="Your name" required>
            <Input autoComplete="name" required value={fullName} onChange={(e) => setFullName(e.target.value)} />
          </Field>
        )}
        <Field
          label="Password"
          hint={invitation.accountExists ? undefined : "At least 10 characters."}
          required
        >
          <Input
            type="password"
            autoComplete={invitation.accountExists ? "current-password" : "new-password"}
            required
            value={password}
            onChange={(e) => setPassword(e.target.value)}
          />
        </Field>
        <Button
          type="submit"
          variant="primary"
          size="lg"
          loading={busy}
          disabled={!password || (!invitation.accountExists && !fullName.trim())}
        >
          Join organization
        </Button>
      </form>
    </AuthCard>
  );
}
