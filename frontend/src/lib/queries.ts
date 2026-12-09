/**
 * Query keys are always prefixed with the organization id, so cached data from one tenant can never
 * be shown after switching to another (the cache is also cleared on switch/logout as a second guard).
 */
export const keys = {
  dashboard: (org: string) => [org, "dashboard"] as const,
  demo: (org: string) => [org, "demo"] as const,
  stages: (org: string) => [org, "stages"] as const,
  board: (org: string) => [org, "board"] as const,
  deals: (org: string, params: object) => [org, "deals", params] as const,
  companies: (org: string, params: object) => [org, "companies", params] as const,
  companyOptions: (org: string) => [org, "company-options"] as const,
  contacts: (org: string, params: object) => [org, "contacts", params] as const,
  projects: (org: string, params: object) => [org, "projects", params] as const,
  projectOptions: (org: string) => [org, "project-options"] as const,
  tasks: (org: string, params: object) => [org, "tasks", params] as const,
  invoices: (org: string, params: object) => [org, "invoices", params] as const,
  expenses: (org: string, params: object) => [org, "expenses", params] as const,
  finance: (org: string) => [org, "finance"] as const,
  aiStatus: (org: string) => [org, "ai-status"] as const,
  aiRequests: (org: string, page: number) => [org, "ai-requests", page] as const,
  automations: (org: string) => [org, "automations"] as const,
  automationRuns: (org: string, page: number) => [org, "automation-runs", page] as const,
  members: (org: string) => [org, "members"] as const,
  invitations: (org: string) => [org, "invitations"] as const,
  subscription: (org: string) => [org, "subscription"] as const,
  audit: (org: string, page: number) => [org, "audit", page] as const,
};

/** Everything CRM/dashboard shows derives from the same records, so mutations invalidate by prefix. */
export const orgScope = (org: string) => [org] as const;
