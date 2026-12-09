"use client";

import { useMutation } from "@tanstack/react-query";
import { useState, type FormEvent } from "react";
import { Button } from "@/components/ui/button";
import { Card, CardHeader } from "@/components/ui/card";
import { Field, Input } from "@/components/ui/field";
import { useToast } from "@/components/ui/toast";
import { ApiError, api, describeError, setSession } from "@/lib/api";
import { useAuth, useMe } from "@/lib/auth";
import type { AuthResponse, Me } from "@/lib/types";

export function ProfileTab() {
  return (
    <div className="grid gap-6">
      <ProfileForm />
      <PasswordForm />
    </div>
  );
}

function ProfileForm() {
  const me = useMe();
  const { updateMe } = useAuth();
  const toast = useToast();
  const [fullName, setFullName] = useState(me.user.fullName);

  const save = useMutation({
    mutationFn: () => api.patch<Me>("/api/me", { fullName: fullName.trim() }),
    onSuccess: (updated) => {
      updateMe(updated);
      toast.success("Profile updated");
    },
    onError: (error) => toast.error(describeError(error)),
  });

  return (
    <Card>
      <CardHeader title="Profile" />
      <form
        className="grid gap-4 p-4"
        onSubmit={(event: FormEvent) => {
          event.preventDefault();
          save.mutate();
        }}
      >
        <Field label="Full name" required>
          <Input value={fullName} onChange={(e) => setFullName(e.target.value)} autoComplete="name" />
        </Field>
        <Field label="Email" hint="Your sign-in email can't be changed yet.">
          <Input value={me.user.email} disabled readOnly />
        </Field>
        <div>
          <Button type="submit" variant="primary" loading={save.isPending} disabled={!fullName.trim() || fullName.trim() === me.user.fullName}>
            Save
          </Button>
        </div>
      </form>
    </Card>
  );
}

function PasswordForm() {
  const toast = useToast();
  const [current, setCurrent] = useState("");
  const [next, setNext] = useState("");
  const [error, setError] = useState<string | null>(null);

  const change = useMutation({
    mutationFn: () => api.post<AuthResponse>("/api/me/password", { currentPassword: current, newPassword: next }),
    onSuccess: (session) => {
      setSession(session);
      setCurrent("");
      setNext("");
      setError(null);
      toast.success("Password changed. Other devices will be signed out within 15 minutes.");
    },
    onError: (err) => setError(err instanceof ApiError ? err.fieldErrors.newPassword ?? err.message : describeError(err)),
  });

  return (
    <Card>
      <CardHeader title="Password" description="Changing it signs you out on other devices (within 15 minutes)." />
      <form
        className="grid gap-4 p-4"
        onSubmit={(event: FormEvent) => {
          event.preventDefault();
          setError(null);
          change.mutate();
        }}
      >
        {error ? (
          <p role="alert" className="rounded-md bg-danger-soft px-3 py-2 text-[13px] text-danger">
            {error}
          </p>
        ) : null}
        <Field label="Current password" required>
          <Input type="password" autoComplete="current-password" value={current} onChange={(e) => setCurrent(e.target.value)} />
        </Field>
        <Field label="New password" hint="10 to 72 characters." required>
          <Input type="password" autoComplete="new-password" value={next} onChange={(e) => setNext(e.target.value)} />
        </Field>
        <div>
          <Button type="submit" variant="primary" loading={change.isPending} disabled={!current || next.length < 10}>
            Change password
          </Button>
        </div>
      </form>
    </Card>
  );
}
