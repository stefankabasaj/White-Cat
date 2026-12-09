"use client";

import { useQuery } from "@tanstack/react-query";
import { History } from "lucide-react";
import { useState } from "react";
import { DataTable, type Column } from "@/components/ui/data-table";
import { EmptyState } from "@/components/ui/empty-state";
import { api } from "@/lib/api";
import { useMe } from "@/lib/auth";
import { actionLabel, formatRelative } from "@/lib/format";
import { keys } from "@/lib/queries";
import type { AuditEntry, PageResponse } from "@/lib/types";

export function ActivityTab() {
  const org = useMe().organization.id;
  const [page, setPage] = useState(0);
  const query = useQuery({
    queryKey: keys.audit(org, page),
    queryFn: () => api.get<PageResponse<AuditEntry>>("/api/audit-log", { page, size: 25 }),
    placeholderData: (previous) => previous,
  });

  const columns: Column<AuditEntry>[] = [
    { key: "action", header: "Event", render: (e) => <span className="font-medium text-fg">{actionLabel(e.action)}</span> },
    { key: "summary", header: "Detail", render: (e) => <span className="text-fg-muted">{e.summary ?? "—"}</span> },
    { key: "actor", header: "By", render: (e) => <span className="text-fg-muted">{e.actorName ?? "System"}</span> },
    { key: "at", header: "When", render: (e) => <span className="text-fg-subtle">{formatRelative(e.createdAt)}</span> },
  ];

  return (
    <DataTable
      columns={columns}
      rows={query.data?.items}
      rowKey={(e) => e.id}
      loading={query.isFetching}
      error={query.error}
      onRetry={() => void query.refetch()}
      empty={<EmptyState icon={History} title="No activity yet" description="Changes to members, invitations and CRM records are recorded here." />}
      pagination={
        query.data
          ? { page: query.data.page, size: query.data.size, totalItems: query.data.totalItems, totalPages: query.data.totalPages, onChange: setPage }
          : undefined
      }
    />
  );
}
