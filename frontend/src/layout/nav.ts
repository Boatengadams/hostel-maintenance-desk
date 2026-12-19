import type { IconName } from "../ui";

/** Menu items. `permission` hides items the user can't use; the first 5 visible "mobile" items form the phone tab bar. */
export interface NavItem {
  to: string;
  label: string;
  icon: IconName;
  permission?: string;
  /** Shown only when the user does NOT have this permission (e.g. Home for non-staff). */
  unless?: string;
  mobile?: boolean;
  end?: boolean;
}

export const nav: NavItem[] = [
  { to: "/", label: "Home", icon: "home", permission: "tickets:report", end: true, mobile: true },
  { to: "/tickets", label: "My tickets", icon: "list", permission: "tickets:report", mobile: true },
  { to: "/report", label: "Report", icon: "plus", permission: "tickets:report", mobile: true },
  { to: "/manage", label: "Queue", icon: "inbox", permission: "tickets:manage", end: true, mobile: true },
  { to: "/manage/insights", label: "Insights", icon: "chart", permission: "insights:read", mobile: true },
  { to: "/manage/artisans", label: "Artisans", icon: "tool", permission: "artisans:manage" },
  { to: "/jobs", label: "My jobs", icon: "tool", permission: "jobs:work", mobile: true },
  { to: "/notifications", label: "Alerts", icon: "bell", mobile: true },
  { to: "/account", label: "Profile", icon: "user", mobile: true },
  { to: "/admin/catalog", label: "Hostels & trades", icon: "settings", permission: "catalog:manage" },
  { to: "/admin/users", label: "Users", icon: "user", permission: "users:read" },
  { to: "/admin/roles", label: "Roles", icon: "settings", permission: "roles:read" },
  { to: "/admin/audit", label: "Audit log", icon: "list", permission: "audit:read" },
  { to: "/admin/ai", label: "AI activity", icon: "chart", permission: "ai:read" },
];

export const appName = "Hostel Maintenance Desk";
