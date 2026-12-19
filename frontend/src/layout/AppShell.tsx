import { Link, NavLink, Outlet, useLocation, useNavigate } from "react-router";
import { useQuery } from "@tanstack/react-query";
import { useAuth } from "../auth/AuthProvider";
import { api } from "../lib/api";
import { useLiveUpdates } from "../lib/live";
import { useState } from "react";
import { Button, Dialog, Icon, cn } from "../ui";
import { appName, nav } from "./nav";

function Wordmark() {
  return (
    <Link to="/" className="flex items-center gap-2 font-bold tracking-tight">
      <span aria-hidden="true" className="grid size-8 place-items-center rounded-xl bg-accent text-on-accent">
        <Icon name="tool" className="size-4" />
      </span>
      <span className="leading-tight">
        Hostel <span className="text-accent">Maintenance</span> Desk
      </span>
    </Link>
  );
}

export function AppShell() {
  const { user, can, logout } = useAuth();
  const navigate = useNavigate();
  const { pathname } = useLocation();
  useLiveUpdates(!!user);

  const unread = useQuery({
    queryKey: ["notifications", "unread-count"],
    queryFn: () => api<{ count: number }>("/api/notifications/unread-count"),
    refetchInterval: 120_000,
  });
  const count = unread.data?.count ?? 0;
  const items = nav.filter((i) => !i.permission || can(i.permission));
  // Phones show at most 5 tabs. If a role has more screens, the 5th tab is "More" and lists the rest.
  const mobile = items.filter((i) => i.mobile);
  const needsMore = mobile.length > 5 || items.some((i) => !i.mobile);
  const tabs = needsMore ? mobile.slice(0, 4) : mobile;
  const more = items.filter((i) => !tabs.includes(i));
  const [moreOpen, setMoreOpen] = useState(false);

  const signOut = async () => {
    await logout();
    navigate("/login", { replace: true });
  };

  return (
    <div className="min-h-dvh lg:grid lg:grid-cols-[16rem_1fr]">
      <a href="#main" className="sr-only focus:not-sr-only focus:fixed focus:left-4 focus:top-4 focus:z-50 focus:rounded-control focus:bg-surface focus:px-3 focus:py-2">
        Skip to content
      </a>

      <aside className="sticky top-0 hidden h-dvh flex-col border-r border-line bg-surface lg:flex">
        <div className="flex h-16 items-center px-5">
          <Wordmark />
        </div>
        <nav aria-label="Main" className="flex flex-1 flex-col gap-1 overflow-y-auto p-3">
          {items.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.end}
              className={({ isActive }) =>
                cn(
                  "flex items-center gap-3 rounded-control px-3 py-2.5 text-sm font-medium",
                  isActive ? "bg-accent-soft text-accent" : "text-ink-muted hover:bg-surface-2 hover:text-ink",
                )
              }
            >
              <Icon name={item.icon} />
              <span className="flex-1">{item.label}</span>
              {item.to === "/notifications" && count > 0 && (
                <span className="rounded-full bg-accent px-1.5 text-xs font-semibold text-on-accent">{count}</span>
              )}
            </NavLink>
          ))}
        </nav>
        <div className="border-t border-line p-3">
          <p className="truncate px-3 text-sm font-medium">{user?.fullName}</p>
          <p className="truncate px-3 text-xs text-ink-subtle">{user?.email}</p>
          <Button variant="ghost" size="sm" className="mt-2 w-full justify-start" onClick={signOut}>
            <Icon name="logout" className="size-4" /> Sign out
          </Button>
        </div>
      </aside>

      <div className="flex min-w-0 flex-col pb-28 lg:pb-0">
        <header className="glass sticky top-0 z-30 flex h-14 items-center justify-between border-x-0 border-t-0 px-4 lg:hidden">
          <Wordmark />
        </header>
        <main id="main" key={pathname} className="page-enter mx-auto w-full max-w-5xl flex-1 px-4 py-6 sm:px-6 lg:py-8">
          <Outlet />
        </main>
        <footer className="hidden border-t border-line px-6 py-4 text-xs text-ink-subtle lg:block">
          {appName} · Built by BAGSGRAPHICS TECHNOLOGIES
        </footer>
      </div>

      <nav aria-label="Tabs" className="fixed inset-x-3 bottom-[max(0.75rem,env(safe-area-inset-bottom))] z-40 lg:hidden">
        <ul className="glass mx-auto flex max-w-md justify-around rounded-full px-2">
          {tabs.map((t) => (
            <li key={t.to} className="flex-1">
              <NavLink
                to={t.to}
                end={t.end}
                className={({ isActive }) =>
                  cn("relative flex flex-col items-center gap-0.5 py-2 text-[11px] font-semibold transition-transform duration-100 active:scale-90", isActive ? "text-accent" : "text-ink-muted")
                }
              >
                {t.to === "/report" ? (
                  <span className="-mt-6 grid size-13 place-items-center rounded-full bg-accent text-on-accent shadow-pop ring-4 ring-canvas">
                    <Icon name="plus" className="size-6" />
                  </span>
                ) : (
                  <Icon name={t.icon} className="size-6" />
                )}
                {t.label}
                {t.to === "/notifications" && count > 0 && (
                  <span className="absolute right-1/4 top-1 rounded-full bg-accent px-1 text-[10px] text-on-accent">{count}</span>
                )}
              </NavLink>
            </li>
          ))}
          {needsMore && (
            <li className="flex-1">
              <button
                type="button"
                onClick={() => setMoreOpen(true)}
                className="flex w-full flex-col items-center gap-0.5 py-2 text-[11px] font-semibold text-ink-muted transition-transform duration-100 active:scale-90"
              >
                <Icon name="list" className="size-6" />
                More
              </button>
            </li>
          )}
        </ul>
      </nav>
      <Dialog open={moreOpen} onClose={() => setMoreOpen(false)} title="More">
        <nav aria-label="More" className="flex flex-col gap-1">
          {more.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.end}
              onClick={() => setMoreOpen(false)}
              className={({ isActive }) =>
                cn("flex items-center gap-3 rounded-control px-3 py-3 text-[15px] font-medium", isActive ? "bg-accent-soft text-accent" : "hover:bg-surface-2")
              }
            >
              <Icon name={item.icon} />
              {item.label}
            </NavLink>
          ))}
          <button type="button" onClick={signOut} className="flex items-center gap-3 rounded-control px-3 py-3 text-left text-[15px] font-medium text-danger hover:bg-danger-soft">
            <Icon name="logout" /> Sign out
          </button>
        </nav>
      </Dialog>
    </div>
  );
}
