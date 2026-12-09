"use client";

import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { Suspense, useEffect, useState, type FormEvent } from "react";
import { AuthCard, FormError } from "@/components/auth/auth-card";
import { Button } from "@/components/ui/button";
import { Field, Input } from "@/components/ui/field";
import { Skeleton } from "@/components/ui/skeleton";
import { describeError, request } from "@/lib/api";

export default function ResetPasswordPage() {
  return (
    <Suspense fallback={<Skeleton className="h-64 w-full" />}>
      <ResetPassword />
    </Suspense>
  );
}

function ResetPassword() {
  const fromUrl = useSearchParams().get("token") ?? "";
  // Kept in memory and removed from the address bar, like invitation tokens.
  const [kept, setKept] = useState(fromUrl);
  if (fromUrl && fromUrl !== kept) setKept(fromUrl);
  const token = fromUrl || kept;
  useEffect(() => {
    if (fromUrl) window.history.replaceState(window.history.state, "", window.location.pathname);
  }, [fromUrl]);

  const [password, setPassword] = useState("");
  const [confirm, setConfirm] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [done, setDone] = useState(false);

  if (!token) {
    return (
      <AuthCard title="Reset link not found" description="This link is missing its token. Ask an admin of your organization for a new one.">
        <Link href="/login" className="text-[13px] font-medium text-fg hover:underline">
          Go to sign in
        </Link>
      </AuthCard>
    );
  }
  if (done) {
    return (
      <AuthCard title="Password updated" description="Other sessions end within 15 minutes. Sign in with your new password.">
        <Link href="/login" className="text-[13px] font-medium text-fg hover:underline">
          Go to sign in
        </Link>
      </AuthCard>
    );
  }

  const mismatch = confirm !== "" && confirm !== password;
  const tooShort = password !== "" && [...password].length < 10;

  async function submit(event: FormEvent) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await request<void>("/api/auth/reset-password", { method: "POST", body: { token, newPassword: password }, auth: false });
      setDone(true);
    } catch (err) {
      setError(describeError(err));
      setBusy(false);
    }
  }

  return (
    <AuthCard title="Choose a new password" description="Your admin gave you this one-time link.">
      <form onSubmit={submit} className="grid gap-4" noValidate>
        <FormError message={error} />
        <Field label="New password" hint="At least 10 characters." error={tooShort ? "Use at least 10 characters" : undefined} required>
          <Input type="password" autoComplete="new-password" required value={password} onChange={(e) => setPassword(e.target.value)} invalid={tooShort} />
        </Field>
        <Field label="Repeat password" error={mismatch ? "Passwords do not match" : undefined} required>
          <Input type="password" autoComplete="new-password" required value={confirm} onChange={(e) => setConfirm(e.target.value)} invalid={mismatch} />
        </Field>
        <Button type="submit" variant="primary" size="lg" loading={busy} disabled={!password || tooShort || password !== confirm}>
          Set new password
        </Button>
      </form>
    </AuthCard>
  );
}
