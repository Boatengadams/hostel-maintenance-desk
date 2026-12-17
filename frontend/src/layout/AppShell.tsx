import { useState } from "react";
import { Link, NavLink, Outlet, useNavigate } from "react-router";
import { useQuery } from "@tanstack/react-query";
import { useAuth } from "../auth/AuthProvider";
import { api } from "../lib/api";
import { Button, cn } from "../ui";
import { appName, nav } from "./nav";

function initials(name: string) {
  return name
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((p) => p[0]?.toUpperCase())
    .join("");
}

export function AppShell() {
  const { user, can, logout } = useAuth();
  const navigate = useNavigate();
  const [menuOpen, setMenuOpen] = useState(false);

  const unread = useQuery({
    queryKey: ["notifications", "unread-count"],
    queryFn: () => api<{ count: number }>("/api/notifications/unread-count"),
    refetchInterval: 60_000,
  });

  const groups = nav
    .map((g) => ({ ...g, items: g.items.filter((i) => !i.permission || can(i.permission)) }))
    .filter((g) => g.items.length > 0);

  const sidebar = (
    <nav aria-label="Main" className="flex flex-col gap-6 p-4">
      {groups.map((g, gi) => (
        <div key={gi} className="flex flex-col gap-1">
          {g.label && <p className="px-3 pb-1 text-xs font-medium uppercase tracking-wide text-ink-subtle">{g.label}</p>}
          {g.items.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.end}
              className={({ isActive }) =>
                cn(
                  "flex items-center justify-between rounded-control px-3 py-2 text-sm",
                  isActive ? "bg-accent-soft font-medium text-accent" : "text-ink-muted hover:bg-surface-2 hover:text-ink",
                )
              }
            >
              {item.label}
              {item.to === "/notifications" && (unread.data?.count ?? 0) > 0 && (
                <span className="rounded-full bg-accent px-1.5 text-xs font-medium text-on-accent">{unread.data?.count}</span>
              )}
            </NavLink>
          ))}
        </div>
      ))}
    </nav>
  );

  return (
    <div className="min-h-dvh lg:grid lg:grid-cols-[15rem_1fr]">
      <a href="#main" className="sr-only focus:not-sr-only focus:fixed focus:left-4 focus:top-4 focus:z-50 focus:rounded-control focus:bg-surface focus:px-3 focus:py-2">
        Skip to content
      </a>

      <aside className="hidden border-r border-line bg-surface lg:block">
        <div className="flex h-14 items-center border-b border-line px-6">
          <Link to="/" className="font-semibold tracking-tight">
            {appName}
          </Link>
        </div>
        {sidebar}
      </aside>

      <div className="flex min-w-0 flex-col">
        <header className="sticky top-0 z-30 flex h-14 items-center justify-between gap-3 border-b border-line bg-surface/95 px-4 backdrop-blur sm:px-6">
          <div className="flex items-center gap-2 lg:hidden">
            <Button variant="ghost" size="sm" aria-expanded={menuOpen} aria-controls="mobile-nav" onClick={() => setMenuOpen((o) => !o)}>
              Menu
            </Button>
            <Link to="/" className="font-semibold">
              {appName}
            </Link>
          </div>
          <div className="ml-auto flex items-center gap-3">
            <Link to="/account" className="flex items-center gap-2 rounded-control px-2 py-1 text-sm hover:bg-surface-2">
              <span aria-hidden="true" className="grid size-8 place-items-center rounded-full bg-accent-soft text-xs font-semibold text-accent">
                {initials(user?.fullName ?? "")}
              </span>
              <span className="hidden max-w-40 truncate sm:inline">{user?.fullName}</span>
            </Link>
            <Button
              variant="secondary"
              size="sm"
              onClick={async () => {
                await logout();
                navigate("/login", { replace: true });
              }}
            >
              Sign out
            </Button>
          </div>
        </header>

        {menuOpen && (
          <div id="mobile-nav" className="border-b border-line bg-surface lg:hidden" onClick={() => setMenuOpen(false)}>
            {sidebar}
          </div>
        )}

        <main id="main" className="mx-auto w-full max-w-6xl flex-1 px-4 py-8 sm:px-6">
          <Outlet />
        </main>

        <footer className="border-t border-line px-6 py-4 text-xs text-ink-subtle">Built by BAGSGRAPHICS TECHNOLOGIES</footer>
      </div>
    </div>
  );
}
