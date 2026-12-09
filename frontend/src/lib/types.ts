// Mirrors the backend DTOs (Java records). Keep in sync with com.whitecat.os.*Dtos / views.

export type Role = "OWNER" | "ADMIN" | "MEMBER" | "VIEWER";
export const ROLE_ORDER: Role[] = ["VIEWER", "MEMBER", "ADMIN", "OWNER"];

export interface UserDto {
  id: string;
  email: string;
  fullName: string;
}

export interface OrganizationDto {
  id: string;
  name: string;
  slug: string;
  currency: string;
}

export interface MembershipDto {
  organizationId: string;
  organizationName: string;
  role: Role;
}

export interface Me {
  user: UserDto;
  organization: OrganizationDto;
  role: Role;
  memberships: MembershipDto[];
}

export interface AuthResponse {
  accessToken: string;
  tokenType: string;
  expiresIn: number;
  me: Me;
}

export interface PageResponse<T> {
  items: T[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
}

// ---- CRM ----

export type CompanyType = "PROSPECT" | "CLIENT" | "PARTNER" | "INACTIVE";
export const COMPANY_TYPES: CompanyType[] = ["PROSPECT", "CLIENT", "PARTNER", "INACTIVE"];

export interface Company {
  id: string;
  name: string;
  type: CompanyType;
  website: string | null;
  industry: string | null;
  email: string | null;
  phone: string | null;
  notes: string | null;
  demo: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface CompanyInput {
  name: string;
  type: CompanyType;
  website?: string | null;
  industry?: string | null;
  email?: string | null;
  phone?: string | null;
  notes?: string | null;
}

export interface Contact {
  id: string;
  companyId: string | null;
  companyName: string | null;
  firstName: string;
  lastName: string;
  email: string | null;
  phone: string | null;
  jobTitle: string | null;
  notes: string | null;
  demo: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface ContactInput {
  companyId?: string | null;
  firstName: string;
  lastName: string;
  email?: string | null;
  phone?: string | null;
  jobTitle?: string | null;
  notes?: string | null;
}

export type StageKind = "OPEN" | "WON" | "LOST";

export interface Stage {
  id: string;
  name: string;
  position: number;
  kind: StageKind;
  probability: number;
}

export interface Deal {
  id: string;
  title: string;
  companyId: string | null;
  companyName: string | null;
  contactId: string | null;
  contactName: string | null;
  stageId: string;
  stageName: string | null;
  stageKind: StageKind | null;
  amount: number;
  expectedCloseDate: string | null;
  closedAt: string | null;
  ownerId: string | null;
  ownerName: string | null;
  notes: string | null;
  demo: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface DealInput {
  title: string;
  companyId?: string | null;
  contactId?: string | null;
  stageId: string;
  amount: number;
  expectedCloseDate?: string | null;
  ownerId?: string | null;
  notes?: string | null;
}

export interface BoardColumn {
  stage: Stage;
  dealCount: number;
  totalAmount: number;
  deals: Deal[];
}

// ---- projects ----

export type ProjectStatus = "PLANNED" | "ACTIVE" | "ON_HOLD" | "COMPLETED" | "CANCELLED";
export const PROJECT_STATUSES: ProjectStatus[] = ["PLANNED", "ACTIVE", "ON_HOLD", "COMPLETED", "CANCELLED"];

export interface Project {
  id: string;
  name: string;
  description: string | null;
  status: ProjectStatus;
  companyId: string | null;
  companyName: string | null;
  ownerId: string | null;
  ownerName: string | null;
  startDate: string | null;
  dueDate: string | null;
  budget: number | null;
  taskCount: number;
  doneCount: number;
  demo: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface ProjectInput {
  name: string;
  description?: string | null;
  status: ProjectStatus;
  companyId?: string | null;
  ownerId?: string | null;
  startDate?: string | null;
  dueDate?: string | null;
  budget?: number | null;
}

export type TaskStatus = "TODO" | "IN_PROGRESS" | "IN_REVIEW" | "DONE";
export const TASK_STATUSES: TaskStatus[] = ["TODO", "IN_PROGRESS", "IN_REVIEW", "DONE"];
export type TaskPriority = "LOW" | "MEDIUM" | "HIGH";
export const TASK_PRIORITIES: TaskPriority[] = ["LOW", "MEDIUM", "HIGH"];

export interface Task {
  id: string;
  projectId: string;
  projectName: string | null;
  title: string;
  description: string | null;
  status: TaskStatus;
  priority: TaskPriority;
  assigneeId: string | null;
  assigneeName: string | null;
  dueDate: string | null;
  completedAt: string | null;
  demo: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface TaskInput {
  projectId: string;
  title: string;
  description?: string | null;
  status: TaskStatus;
  priority: TaskPriority;
  assigneeId?: string | null;
  dueDate?: string | null;
}

// ---- organization ----

export interface Member {
  userId: string;
  email: string;
  fullName: string;
  role: Role;
  joinedAt: string;
}

export type InvitationStatus = "PENDING" | "EXPIRED" | "ACCEPTED" | "REVOKED";

export interface Invitation {
  id: string;
  email: string;
  role: Role;
  status: InvitationStatus;
  createdAt: string;
  expiresAt: string;
}

export interface CreatedInvitation {
  invitation: Invitation;
  acceptUrl: string;
}

export interface InvitationLookup {
  organizationName: string;
  email: string;
  role: Role;
  accountExists: boolean;
}

export interface Subscription {
  plan: "FREE" | "TEAM" | "BUSINESS";
  planLabel: string;
  status: "ACTIVE" | "TRIALING" | "PAST_DUE" | "CANCELED";
  seatLimit: number;
  members: number;
  pendingInvitations: number;
  currentPeriodEnd: string | null;
}

export interface AuditEntry {
  id: string;
  action: string;
  entityType: string | null;
  entityId: string | null;
  summary: string | null;
  createdAt: string;
  actorName: string | null;
}

export interface DemoStatus {
  loaded: boolean;
  companies: number;
}

// ---- dashboard ----

export interface DashboardSummary {
  currency: string;
  empty: boolean;
  kpis: {
    openPipelineValue: number;
    openDeals: number;
    wonThisMonth: number;
    wonLastMonth: number;
    winRate90d: number | null;
    averageWonDeal90d: number | null;
  };
  counts: {
    clients: number;
    prospects: number;
    contacts: number;
    members: number;
    pendingInvitations: number;
    activeProjects: number;
    openTasks: number;
  };
  pipeline: { stageId: string; name: string; kind: StageKind; deals: number; amount: number }[];
  revenueByMonth: { month: string; won: number }[];
  signals: { id: string; severity: "warning" | "info"; title: string; detail: string; count: number }[];
  recentActivity: { action: string; summary: string | null; actorName: string | null; at: string }[];
}

export type InvoiceStatus = "DRAFT" | "SENT" | "PAID" | "VOID";
export const INVOICE_STATUSES: InvoiceStatus[] = ["DRAFT", "SENT", "PAID", "VOID"];
/** Mirrors InvoiceStatus.allowedNext() on the server (the server remains the authority). */
export const INVOICE_TRANSITIONS: Record<InvoiceStatus, InvoiceStatus[]> = {
  DRAFT: ["SENT", "VOID"],
  SENT: ["PAID", "DRAFT", "VOID"],
  PAID: ["SENT"],
  VOID: [],
};

export interface InvoiceItem {
  description: string;
  quantity: number;
  unitPrice: number;
  amount: number;
}

export interface Invoice {
  id: string;
  number: string;
  status: InvoiceStatus;
  overdue: boolean;
  companyId: string | null;
  companyName: string | null;
  projectId: string | null;
  projectName: string | null;
  issueDate: string;
  dueDate: string;
  notes: string | null;
  total: number;
  paidAt: string | null;
  items: InvoiceItem[];
  demo: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface InvoiceInput {
  companyId: string | null;
  projectId: string | null;
  issueDate: string;
  dueDate: string;
  notes: string | null;
  items: { description: string; quantity: number; unitPrice: number }[];
}

export type ExpenseCategory = "SOFTWARE" | "HARDWARE" | "CONTRACTORS" | "MARKETING" | "TRAVEL" | "OFFICE" | "TAXES" | "OTHER";
export const EXPENSE_CATEGORIES: ExpenseCategory[] = ["SOFTWARE", "HARDWARE", "CONTRACTORS", "MARKETING", "TRAVEL", "OFFICE", "TAXES", "OTHER"];

export interface Expense {
  id: string;
  description: string;
  category: ExpenseCategory;
  vendor: string | null;
  amount: number;
  expenseDate: string;
  projectId: string | null;
  projectName: string | null;
  demo: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface ExpenseInput {
  description: string;
  category: ExpenseCategory;
  vendor: string | null;
  amount: number;
  expenseDate: string;
  projectId: string | null;
}

export interface FinanceSummary {
  currency: string;
  outstanding: number;
  outstandingCount: number;
  overdue: number;
  overdueCount: number;
  receivedThisMonth: number;
  spentThisMonth: number;
  netThisMonth: number;
  draftTotal: number;
  months: { month: string; received: number; spent: number }[];
}

export interface AiStatus {
  configured: boolean;
  model: string | null;
  monthlyLimit: number;
  usedThisMonth: number;
}

export type AiActionStatus = "PENDING" | "APPROVED" | "EXECUTED" | "REJECTED" | "FAILED";

export interface AiAction {
  id: string;
  type: "CREATE_TASK";
  status: AiActionStatus;
  projectId: string | null;
  projectName: string | null;
  title: string;
  description: string | null;
  priority: TaskPriority;
  dueDate: string | null;
  reason: string | null;
  decidedByName: string | null;
  decidedAt: string | null;
  resultTaskId: string | null;
  error: string | null;
}

export interface AiRequest {
  id: string;
  prompt: string;
  reply: string | null;
  status: "COMPLETED" | "FAILED";
  error: string | null;
  model: string | null;
  inputTokens: number;
  outputTokens: number;
  userName: string | null;
  createdAt: string;
  actions: AiAction[];
}

export interface AutomationRule {
  id: string;
  name: string;
  enabled: boolean;
  trigger: "INVOICE_OVERDUE";
  minDaysOverdue: number;
  projectId: string | null;
  projectName: string | null;
  taskTitle: string;
  taskPriority: "LOW" | "MEDIUM" | "HIGH";
  /** The rule's project was deleted: it creates nothing until a new project is chosen. */
  paused: boolean;
  runCount: number;
  createdAt: string;
  updatedAt: string;
}

export interface AutomationRuleInput {
  name: string;
  enabled: boolean;
  minDaysOverdue: number;
  projectId: string;
  taskTitle: string;
  taskPriority: "LOW" | "MEDIUM" | "HIGH";
}

export interface AutomationRun {
  id: string;
  ruleId: string;
  ruleName: string;
  subjectLabel: string;
  taskId: string | null;
  taskTitle: string | null;
  createdAt: string;
}

export interface AutomationRunResult {
  rulesChecked: number;
  tasksCreated: number;
}

export interface PasswordResetLink {
  resetUrl: string;
  expiresAt: string;
}
