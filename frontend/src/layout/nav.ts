/** Sidebar items. A new system adds its own sections here; `permission` hides items the user can't use. */
export interface NavItem {
  to: string;
  label: string;
  permission?: string;
  end?: boolean;
}

export interface NavGroup {
  label?: string;
  items: NavItem[];
}

export const nav: NavGroup[] = [
  {
    items: [
      { to: "/", label: "Home", end: true },
      { to: "/notifications", label: "Notifications" },
    ],
  },
  {
    label: "Administration",
    items: [
      { to: "/admin/users", label: "Users", permission: "users:read" },
      { to: "/admin/roles", label: "Roles", permission: "roles:read" },
      { to: "/admin/audit", label: "Audit log", permission: "audit:read" },
      { to: "/admin/ai", label: "AI activity", permission: "ai:read" },
    ],
  },
];

export const appName = "Hostel Maintenance Desk";
