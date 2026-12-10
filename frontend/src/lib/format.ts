export function formatMoney(amount: number, currency: string, options: { compact?: boolean; exact?: boolean } = {}): string {
  if (!Number.isFinite(amount)) return "—";
  try {
    return new Intl.NumberFormat("en-US", {
      style: "currency",
      currency,
      notation: options.compact ? "compact" : "standard",
      minimumFractionDigits: options.exact && !options.compact ? 2 : undefined,
      maximumFractionDigits: options.compact ? 1 : options.exact || amount % 1 !== 0 ? 2 : 0,
    }).format(amount);
  } catch {
    return `${currency} ${amount.toLocaleString("en-US")}`;
  }
}

export function formatPercent(ratio: number | null): string {
  if (ratio === null || !Number.isFinite(ratio)) return "—";
  return `${Math.round(ratio * 100)}%`;
}

function dateOnly(iso: string): Date | null {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(iso)) return null;
  const date = new Date(`${iso}T00:00:00`);
  if (!Number.isFinite(date.getTime())) return null;
  const [year, month, day] = iso.split("-").map(Number);
  return date.getFullYear() === year && date.getMonth() + 1 === month && date.getDate() === day ? date : null;
}

export function formatDate(iso: string | null): string {
  if (!iso) return "—";
  // date-only values (yyyy-mm-dd) must not shift with the viewer's timezone
  const date = /^\d{4}-\d{2}-\d{2}$/.test(iso) ? dateOnly(iso) : new Date(iso);
  if (!date || !Number.isFinite(date.getTime())) return "—";
  return date.toLocaleDateString("en-US", { month: "short", day: "numeric", year: "numeric" });
}

export function formatRelative(iso: string, now: Date = new Date()): string {
  const then = new Date(iso).getTime();
  if (Number.isNaN(then)) return "";
  const seconds = Math.round((now.getTime() - then) / 1000);
  if (!Number.isFinite(seconds)) return "";
  if (seconds < -45) return formatDate(iso);
  if (seconds < 45) return "just now";
  const minutes = Math.round(seconds / 60);
  if (minutes < 60) return `${minutes}m ago`;
  const hours = Math.round(minutes / 60);
  if (hours < 24) return `${hours}h ago`;
  const days = Math.round(hours / 24);
  if (days < 30) return `${days}d ago`;
  return formatDate(iso);
}

/** True when an expected-close date (yyyy-mm-dd) is before today in the viewer's calendar. */
export function isOverdue(expectedCloseDate: string | null, now: Date = new Date()): boolean {
  if (!expectedCloseDate) return false;
  const due = dateOnly(expectedCloseDate);
  if (!due) return false;
  const today = new Date(now.getFullYear(), now.getMonth(), now.getDate());
  return due.getTime() < today.getTime();
}

export function initials(name: string): string {
  const parts = name.trim().split(/\s+/).filter(Boolean);
  if (parts.length === 0) return "?";
  const first = Array.from(parts[0] ?? "")[0] ?? "";
  const last = parts.length > 1 ? (Array.from(parts[parts.length - 1] ?? "")[0] ?? "") : "";
  return (first + last).toUpperCase();
}

export function monthLabel(yyyyMm: string): string {
  const date = dateOnly(`${yyyyMm}-01`);
  return date ? date.toLocaleDateString("en-US", { month: "short" }) : yyyyMm;
}

const ACTION_LABELS: Record<string, string> = {
  "organization.created": "Created the organization",
  "organization.updated": "Updated organization settings",
  "member.role_changed": "Changed a member's role",
  "member.removed": "Removed a member",
  "member.left": "Left the organization",
  "invitation.created": "Created an invitation",
  "invitation.revoked": "Revoked an invitation",
  "invitation.accepted": "Joined the organization",
  "company.created": "Created a company",
  "company.updated": "Updated a company",
  "company.deleted": "Deleted a company",
  "contact.created": "Created a contact",
  "contact.updated": "Updated a contact",
  "contact.deleted": "Deleted a contact",
  "deal.created": "Created a deal",
  "deal.updated": "Updated a deal",
  "deal.stage_changed": "Moved a deal",
  "deal.deleted": "Deleted a deal",
  "project.created": "Created a project",
  "project.updated": "Updated a project",
  "project.deleted": "Deleted a project",
  "task.created": "Created a task",
  "task.updated": "Updated a task",
  "task.status_changed": "Changed a task's status",
  "task.deleted": "Deleted a task",
  "ai.request": "Asked the AI workspace",
  "ai.request_failed": "An AI request failed",
  "ai.action_approved": "Approved an AI-proposed task",
  "ai.action_rejected": "Rejected an AI-proposed task",
  "invoice.created": "Created an invoice",
  "invoice.updated": "Updated an invoice",
  "invoice.status_changed": "Changed an invoice's status",
  "invoice.deleted": "Deleted an invoice",
  "expense.created": "Recorded an expense",
  "expense.updated": "Updated an expense",
  "expense.deleted": "Deleted an expense",
  "user.password_reset_issued": "Issued a password reset link",
  "user.password_reset_used": "A password was reset with a link",
  "automation.created": "Created an automation",
  "automation.updated": "Updated an automation",
  "automation.deleted": "Deleted an automation",
  "automation.fired": "An automation created a task",
  "demo.loaded": "Loaded example data",
  "demo.removed": "Removed example data",
};

export function actionLabel(action: string): string {
  return Object.hasOwn(ACTION_LABELS, action) ? ACTION_LABELS[action]! : action;
}

/** "IN_PROGRESS" -> "In progress" */
export function enumLabel(value: string): string {
  if (value === "TODO") return "To do";
  const text = value.toLowerCase().replace(/_/g, " ");
  return text.charAt(0).toUpperCase() + text.slice(1);
}

/** Today's date in the browser's local time zone as YYYY-MM-DD (what <input type="date"> expects). */
export function todayIso(offsetDays = 0): string {
  const d = new Date();
  d.setDate(d.getDate() + offsetDays);
  const pad = (n: number) => String(n).padStart(2, "0");
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}
