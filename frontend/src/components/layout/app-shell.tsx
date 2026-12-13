"use client";

import { Building2, Check, ChevronsUpDown, Contact, FileText, FolderKanban, Receipt, Sparkles, Workflow, Handshake, LayoutDashboard, ListChecks, LogOut, Menu as MenuIcon, Settings, Wallet, X } from "lucide-react";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useEffect, useRef, useState, type ReactNode } from "react";
import { Avatar } from "@/components/ui/avatar";
import { Button } from "@/components/ui/button";
import { Menu, MenuItem, MenuLabel, MenuSeparator } from "@/components/ui/menu";
import { Skeleton } from "@/components/ui/skeleton";
import { ThemeToggle } from "@/components/ui/theme-toggle";
import { useToast } from "@/components/ui/toast";
import { describeError } from "@/lib/api";
import { useAuth, useMe } from "@/lib/auth";
import { cn } from "@/lib/cn";
import { Logo } from "./logo";

const NAV: { href: string; label: string; icon: typeof Wallet; exact?: boolean }[] = [
  { href: "/dashboard", label: "Overview", icon: LayoutDashboard },
  { href: "/crm/deals", label: "Deals", icon: Handshake },
  { href: "/crm/companies", label: "Companies", icon: Building2 },
  { href: "/crm/contacts", label: "Contacts", icon: Contact },
  { href: "/projects", label: "Projects", icon: FolderKanban },
  { href: "/tasks", label: "Tasks", icon: ListChecks },
  { href: "/finance", label: "Finance", icon: Wallet, exact: true },
  { href: "/finance/invoices", label: "Invoices", icon: FileText },
  { href: "/finance/expenses", label: "Expenses", icon: Receipt },
  { href: "/ai", label: "AI Workspace", icon: Sparkles },
  { href: "/automations", label: "Automations", icon: Workflow },
  { href: "/settings", label: "Settings", icon: Settings },
];

export function AuthGate({ children }: { children: ReactNode }) {
  const { status } = useAuth();
  const router = useRouter();

  useEffect(() => {
    if (status === "unauthenticated") router.replace("/login");
  }, [status, router]);

  if (status !== "authenticated") {
    return (
      <div className="flex min-h-dvh items-center justify-center" aria-busy="true" aria-label="Loading">
        <Skeleton className="h-6 w-32" />
      </div>
    );
  }
  return <Shell>{children}</Shell>;
}

function Shell({ children }: { children: ReactNode }) {
  const pathname = usePathname();
  // Close the drawer when the route changes.
  const [drawerFor, setDrawerFor] = useState<string | null>(null);
  const drawerRef = useRef<HTMLDialogElement>(null);
  const drawer = drawerFor === pathname;
  const setDrawer = (open: boolean) => setDrawerFor(open ? pathname : null);

  useEffect(() => {
    const dialog = drawerRef.current;
    if (!dialog || !drawer) return;
    dialog.showModal();
    const desktop = window.matchMedia("(min-width: 768px)");
    function closeOnDesktop(event: MediaQueryListEvent) {
      if (event.matches) setDrawerFor(null);
    }
    desktop.addEventListener("change", closeOnDesktop);
    return () => {
      desktop.removeEventListener("change", closeOnDesktop);
      if (dialog.open) dialog.close();
    };
  }, [drawer]);

  return (
    <div className="min-h-dvh bg-bg">
      <aside className="fixed inset-y-0 left-0 z-30 hidden w-60 flex-col border-r border-border bg-surface md:flex">
        <SidebarContent pathname={pathname} />
      </aside>

      {drawer ? (
        <dialog
          ref={drawerRef}
          aria-label="Navigation"
          onCancel={(event) => { event.preventDefault(); setDrawer(false); }}
          onClick={(event) => { if (event.target === event.currentTarget) setDrawer(false); }}
          className="fixed inset-y-0 left-0 m-0 h-dvh max-h-dvh w-64 max-w-[85vw] border-0 bg-surface p-0 text-fg"
        >
          <aside className="flex h-full flex-col border-r border-border bg-surface">
            <SidebarContent pathname={pathname} onClose={() => setDrawer(false)} />
          </aside>
        </dialog>
      ) : null}

      <div className="md:pl-60">
        <header className="sticky top-0 z-20 flex h-12 items-center justify-between border-b border-border bg-bg/95 px-4 md:px-6">
          <Button variant="ghost" size="sm" className="px-1.5 md:hidden" aria-label="Open navigation" aria-expanded={drawer} onClick={() => setDrawer(true)}>
            <MenuIcon className="size-4" />
          </Button>
          <div className="hidden md:block" />
          <div className="flex items-center gap-1">
            <ThemeToggle />
            <UserMenu />
          </div>
        </header>
        <main className="mx-auto w-full max-w-6xl px-4 py-6 md:px-6 md:py-8">{children}</main>
      </div>
    </div>
  );
}

function SidebarContent({ pathname, onClose }: { pathname: string; onClose?: () => void }) {
  return (
    <>
      <div className="flex h-12 items-center justify-between px-4">
        <Logo />
        {onClose ? (
          <Button variant="ghost" size="sm" className="px-1.5" onClick={onClose} aria-label="Close navigation">
            <X className="size-4" />
          </Button>
        ) : null}
      </div>
      <div className="px-2 pb-2">
        <OrgSwitcher />
      </div>
      <nav className="min-h-0 flex-1 space-y-0.5 overflow-y-auto px-2 pb-3" aria-label="Main">
        {NAV.map((item) => {
          const active = pathname === item.href || (!item.exact && pathname.startsWith(`${item.href}/`));
          return (
            <Link
              key={item.href}
              href={item.href}
              onClick={onClose}
              aria-current={active ? "page" : undefined}
              className={cn(
                "flex h-8 items-center gap-2.5 rounded-md px-2.5 text-[13px] font-medium",
                active ? "bg-surface-3 text-fg" : "text-fg-muted hover:bg-surface-2 hover:text-fg",
              )}
            >
              <item.icon className="size-4" aria-hidden />
              {item.label}
            </Link>
          );
        })}
      </nav>
    </>
  );
}

function OrgSwitcher() {
  const me = useMe();
  const { switchOrganization } = useAuth();
  const toast = useToast();
  const router = useRouter();

  async function choose(organizationId: string) {
    if (organizationId === me.organization.id) return;
    try {
      await switchOrganization(organizationId);
      router.push("/dashboard");
    } catch (err) {
      toast.error(describeError(err));
    }
  }

  return (
    <Menu
      className="w-56"
      trigger={({ open, toggle }) => (
        <button
          type="button"
          onClick={toggle}
          aria-haspopup="menu" aria-expanded={open}
          className="flex h-9 w-full items-center gap-2 rounded-md border border-border-strong bg-bg px-2 text-left hover:bg-surface-2"
        >
          <Avatar name={me.organization.name} size="sm" />
          <span className="min-w-0 flex-1 truncate text-[13px] font-medium text-fg">{me.organization.name}</span>
          <ChevronsUpDown className="size-3.5 text-fg-subtle" aria-hidden />
        </button>
      )}
    >
      <MenuLabel>Organizations</MenuLabel>
      {me.memberships.map((membership) => (
        <MenuItem
          key={membership.organizationId}
          active={membership.organizationId === me.organization.id}
          onSelect={() => void choose(membership.organizationId)}
          icon={membership.organizationId === me.organization.id ? <Check className="size-3.5" /> : <span className="size-3.5" />}
        >
          {membership.organizationName}
        </MenuItem>
      ))}
    </Menu>
  );
}

function UserMenu() {
  const me = useMe();
  const { logout } = useAuth();
  const router = useRouter();

  return (
    <Menu
      align="right"
      trigger={({ open, toggle }) => (
        <button type="button" onClick={toggle} aria-label="Account menu" aria-haspopup="menu" aria-expanded={open} className="rounded-full">
          <Avatar name={me.user.fullName} />
        </button>
      )}
    >
      <div className="px-2 py-1.5">
        <p className="truncate text-[13px] font-medium text-fg">{me.user.fullName}</p>
        <p className="truncate text-xs text-fg-subtle">{me.user.email}</p>
        <p className="mt-0.5 text-xs text-fg-subtle">{me.role.toLowerCase()}</p>
      </div>
      <MenuSeparator />
      <MenuItem onSelect={() => router.push("/settings")} icon={<Settings className="size-3.5" />}>
        Settings
      </MenuItem>
      <MenuItem
        onSelect={() => {
          void logout().finally(() => router.replace("/login"));
        }}
        icon={<LogOut className="size-3.5" />}
      >
        Sign out
      </MenuItem>
    </Menu>
  );
}
