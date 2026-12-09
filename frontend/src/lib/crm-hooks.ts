"use client";

import { useQuery } from "@tanstack/react-query";
import { api } from "./api";
import { useMe } from "./auth";
import { keys } from "./queries";
import type { Company, Member, PageResponse, Project } from "./types";

/** Company dropdown options shared by the contact and deal forms (first 100 by name). */
export function useCompanyOptions() {
  const org = useMe().organization.id;
  return useQuery({
    queryKey: keys.companyOptions(org),
    queryFn: () => api.get<PageResponse<Company>>("/api/crm/companies", { size: 100, sort: "name", dir: "asc" }),
    select: (page) => page.items,
  });
}

/** Organization members for owner / assignee dropdowns (every role may read the member list). */
export function useMemberOptions() {
  const org = useMe().organization.id;
  return useQuery({
    queryKey: keys.members(org),
    queryFn: () => api.get<Member[]>("/api/organization/members"),
  });
}

/** Project dropdown options for the task form and filters (first 100 by name). */
export function useProjectOptions() {
  const org = useMe().organization.id;
  return useQuery({
    queryKey: keys.projectOptions(org),
    queryFn: () => api.get<PageResponse<Project>>("/api/projects", { size: 100, sort: "name", dir: "asc" }),
    select: (page) => page.items,
  });
}
