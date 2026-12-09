"use client";

import { useState } from "react";
import { ActivityTab } from "@/components/settings/activity-tab";
import { BillingTab } from "@/components/settings/billing-tab";
import { MembersTab } from "@/components/settings/members-tab";
import { OrganizationTab } from "@/components/settings/organization-tab";
import { ProfileTab } from "@/components/settings/profile-tab";
import { PageHeader } from "@/components/ui/page-header";
import { useAuth } from "@/lib/auth";
import { cn } from "@/lib/cn";

type TabId = "profile" | "organization" | "members" | "billing" | "activity";

export default function SettingsPage() {
  const { can } = useAuth();
  const tabs: { id: TabId; label: string; visible: boolean }[] = [
    { id: "profile", label: "Profile", visible: true },
    { id: "organization", label: "Organization", visible: true },
    { id: "members", label: "Members", visible: true },
    { id: "billing", label: "Plan & billing", visible: true },
    { id: "activity", label: "Activity", visible: can("ADMIN") },
  ];
  const [active, setActive] = useState<TabId>("profile");

  return (
    <>
      <PageHeader title="Settings" />
      <div role="tablist" aria-label="Settings sections" className="mb-6 flex gap-1 overflow-x-auto border-b border-border">
        {tabs
          .filter((tab) => tab.visible)
          .map((tab) => (
            <button
              key={tab.id}
              role="tab"
              type="button"
              id={`tab-${tab.id}`}
              aria-selected={active === tab.id}
              aria-controls={`panel-${tab.id}`}
              onClick={() => setActive(tab.id)}
              className={cn(
                "-mb-px h-9 border-b-2 px-3 text-[13px] font-medium whitespace-nowrap",
                active === tab.id ? "border-accent text-fg" : "border-transparent text-fg-subtle hover:text-fg",
              )}
            >
              {tab.label}
            </button>
          ))}
      </div>
      <div role="tabpanel" id={`panel-${active}`} aria-labelledby={`tab-${active}`} className="max-w-3xl">
        {active === "profile" ? <ProfileTab /> : null}
        {active === "organization" ? <OrganizationTab /> : null}
        {active === "members" ? <MembersTab /> : null}
        {active === "billing" ? <BillingTab /> : null}
        {active === "activity" ? <ActivityTab /> : null}
      </div>
    </>
  );
}
