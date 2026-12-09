"use client";

import Link from "next/link";
import { useState, type FormEvent } from "react";
import { AuthCard, FormError } from "@/components/auth/auth-card";
import { Button } from "@/components/ui/button";
import { Field, Input } from "@/components/ui/field";
import { ApiError, describeError } from "@/lib/api";
import { useAuth } from "@/lib/auth";

export default function RegisterPage() {
  const { register } = useAuth();
  const [form, setForm] = useState({ fullName: "", email: "", password: "", organizationName: "" });
  const [error, setError] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [busy, setBusy] = useState(false);

  const set = (key: keyof typeof form) => (event: React.ChangeEvent<HTMLInputElement>) =>
    setForm((current) => ({ ...current, [key]: event.target.value }));

  async function submit(event: FormEvent) {
    event.preventDefault();
    const clientErrors: Record<string, string> = {};
    if (form.password.length < 10) clientErrors.password = "Use at least 10 characters";
    if (Object.keys(clientErrors).length) {
      setFieldErrors(clientErrors);
      return;
    }
    setBusy(true);
    setError(null);
    setFieldErrors({});
    try {
      await register({
        fullName: form.fullName.trim(),
        email: form.email.trim(),
        password: form.password,
        organizationName: form.organizationName.trim(),
      });
    } catch (err) {
      if (err instanceof ApiError && Object.keys(err.fieldErrors).length) {
        setFieldErrors(err.fieldErrors);
      } else {
        setError(describeError(err));
      }
      setBusy(false);
    }
  }

  return (
    <AuthCard
      title="Create your organization"
      description="You'll be the owner. Invite your team afterwards."
      footer={
        <>
          Already have an account?{" "}
          <Link href="/login" className="font-medium text-fg hover:underline">
            Sign in
          </Link>
        </>
      }
    >
      <form onSubmit={submit} className="grid gap-4" noValidate>
        <FormError message={error} />
        <Field label="Your name" error={fieldErrors.fullName} required>
          <Input autoComplete="name" required value={form.fullName} onChange={set("fullName")} invalid={!!fieldErrors.fullName} />
        </Field>
        <Field label="Work email" error={fieldErrors.email} required>
          <Input type="email" autoComplete="email" required value={form.email} onChange={set("email")} invalid={!!fieldErrors.email} />
        </Field>
        <Field label="Password" error={fieldErrors.password} hint="At least 10 characters." required>
          <Input
            type="password"
            autoComplete="new-password"
            required
            value={form.password}
            onChange={set("password")}
            invalid={!!fieldErrors.password}
          />
        </Field>
        <Field label="Organization name" error={fieldErrors.organizationName} required>
          <Input
            autoComplete="organization"
            required
            value={form.organizationName}
            onChange={set("organizationName")}
            invalid={!!fieldErrors.organizationName}
          />
        </Field>
        <Button
          type="submit"
          variant="primary"
          size="lg"
          loading={busy}
          disabled={!form.fullName || !form.email || !form.password || !form.organizationName}
        >
          Create organization
        </Button>
      </form>
    </AuthCard>
  );
}
