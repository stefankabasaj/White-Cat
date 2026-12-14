"use client";

import { useMutation } from "@tanstack/react-query";
import { useState, type FormEvent } from "react";
import { Button } from "@/components/ui/button";
import { Card, CardHeader } from "@/components/ui/card";
import { Field, Input } from "@/components/ui/field";
import { useToast } from "@/components/ui/toast";
import { ApiError, api, describeError } from "@/lib/api";
import { useAuth, useMe } from "@/lib/auth";
import type { OrganizationDto } from "@/lib/types";

export function OrganizationTab() {
  const me = useMe();
  const { can, updateMe } = useAuth();
  const toast = useToast();
  const editable = can("ADMIN");
  const [name, setName] = useState(me.organization.name);
  const [currency, setCurrency] = useState(me.organization.currency);
  const [errors, setErrors] = useState<Record<string, string>>({});

  const save = useMutation({
    mutationFn: () => api.patch<OrganizationDto>("/api/organization", { name: name.trim(), currency: currency.trim().toUpperCase() }),
    onSuccess: (organization) => {
      updateMe({
        ...me,
        organization,
        memberships: me.memberships.map((m) => (m.organizationId === organization.id ? { ...m, organizationName: organization.name } : m)),
      });
      toast.success("Organization updated");
    },
    onError: (error) => {
      if (error instanceof ApiError && Object.keys(error.fieldErrors).length) setErrors(error.fieldErrors);
      else toast.error(describeError(error));
    },
  });

  return (
    <Card>
      <CardHeader title="Organization" description={editable ? undefined : "Only admins can change these settings."} />
      <form
        className="grid gap-4 p-4"
        onSubmit={(event: FormEvent) => {
          event.preventDefault();
          setErrors({});
          save.mutate();
        }}
      >
        <Field label="Name" required error={errors.name}>
          <Input value={name} onChange={(e) => setName(e.target.value)} disabled={!editable} invalid={!!errors.name} />
        </Field>
        <Field label="Currency" hint="Use an ISO currency code such as USD or EUR. Changing it does not convert existing amounts." error={errors.currency}>
          <Input value={currency} onChange={(e) => setCurrency(e.target.value)} disabled={!editable} maxLength={3} invalid={!!errors.currency} />
        </Field>
        <Field label="Workspace URL name">
          <Input value={me.organization.slug} disabled readOnly />
        </Field>
        {editable ? (
          <div>
            <Button
              type="submit"
              variant="primary"
              loading={save.isPending}
              disabled={!name.trim() || (name.trim() === me.organization.name && currency === me.organization.currency)}
            >
              Save
            </Button>
          </div>
        ) : null}
      </form>
    </Card>
  );
}
