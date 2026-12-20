import { Link, NavLink, Outlet, useLocation, useNavigate } from "react-router";
import { useQuery } from "@tanstack/react-query";
import { useAuth } from "../auth/AuthProvider";
import { api } from "../lib/api";
import { useLiveUpdates } from "../lib/live";
import { useRef, useState } from "react";
import { Dialog, HmMark, Icon, cn, useSlidingIndicator } from "../ui";
import { appName, nav } from "./nav";
import { useHallTheme } from "../lib/useHallTheme";
import { Wave } from "./Wave";

function Wordmark() {
  return (
    <Link to="/" className="flex items-center gap-2 font-bold tracking-tight">
      <span aria-hidden="true" className="lift magnetic relative block">
        <HmMark className="size-9 drop-shadow-[0_6px_10px_rgb(181_44_69/0.35)]" />
      </span>
      <span className="leading-tight text-on-brand">
        Hostel <span className="text-accent-bright">Maintenance</span> Desk
      </span>
    </Link>
  );
}

export function AppShell() {
  const { user, can, logout } = useAuth();
  const navigate = useNavigate();
  const { pathname } = useLocation();
  useLiveUpdates(!!user);
  // Everyone: glass cards over a soft wash; students (and single-hall managers) in their hall's colours.
  const student = can("tickets:report") && !can("tickets:manage");
  const manager = can("tickets:manage") && !can("catalog:manage");
  const hall = useHallTheme({ student, manager });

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
  // One liquid pill per menu that slides to the current page.
  const side = useRef<HTMLElement>(null);
  const sidePill = useSlidingIndicator(side, pathname);
  const bar = useRef<HTMLUListElement>(null);
  const lens = useSlidingIndicator<HTMLLIElement>(bar, pathname, 3);

  const signOut = async () => {
    await logout();
    navigate("/login", { replace: true });
  };

  return (
    <div data-portal="glass" data-hall={hall?.name} className="min-h-dvh bg-canvas lg:grid lg:grid-cols-[16rem_1fr] lg:bg-brand">
      <a href="#main" className="sr-only focus:not-sr-only focus:fixed focus:left-4 focus:top-4 focus:z-50 focus:rounded-control focus:bg-surface focus:px-3 focus:py-2">
        Skip to content
      </a>

      <aside className="sticky top-0 hidden h-dvh flex-col bg-brand text-on-brand lg:flex">
        <div className="flex h-16 items-center px-5">
          <Wordmark />
        </div>
        <nav ref={side} aria-label="Main" className="relative isolate flex flex-1 flex-col gap-1 overflow-y-auto p-3">
          <span ref={sidePill} aria-hidden="true" className="liquid pointer-events-none absolute -z-10 rounded-full bg-accent opacity-0" />
          {items.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.end}
              className={({ isActive }) =>
                cn(
                  "press flex items-center gap-3 rounded-full px-3.5 py-2.5 text-sm font-medium transition-colors duration-300",
                  isActive ? "text-on-accent" : "text-on-brand-muted hover:bg-white/8 hover:text-on-brand",
                )
              }
            >
              {({ isActive }) => (
                <>
                  <Icon name={item.icon} weight={isActive ? "fill" : "regular"} />
                  <span className="flex-1">{item.label}</span>
                  {item.to === "/notifications" && count > 0 && (
                    <span className={cn("rounded-full px-1.5 text-xs font-semibold", isActive ? "bg-on-accent text-accent" : "bg-accent text-on-accent")}>{count}</span>
                  )}
                </>
              )}
            </NavLink>
          ))}
        </nav>
        <div className="m-3 rounded-[1.25rem] bg-brand-2 p-3">
          <p className="truncate px-1 text-sm font-semibold">{user?.fullName}</p>
          <p className="truncate px-1 text-xs text-on-brand-muted">{user?.email}</p>
          <button
            type="button"
            onClick={signOut}
            className="press mt-2 flex h-9 w-full items-center gap-2 rounded-full px-2 text-sm font-semibold text-on-brand-muted transition-colors hover:bg-white/8 hover:text-on-brand"
          >
            <Icon name="logout" className="size-4" /> Sign out
          </button>
        </div>
      </aside>

      <div className="relative isolate flex min-w-0 flex-col bg-canvas pb-28 lg:my-2 lg:mr-2 lg:min-h-[calc(100dvh-1rem)] lg:overflow-hidden lg:rounded-[var(--radius-sweep)] lg:pb-0">
        <div aria-hidden="true" className="hall-wash pointer-events-none absolute inset-0 -z-10" />
        <header className="lg:hidden">
          <div className="flex h-14 items-center bg-brand px-4 pt-1">
            <Wordmark />
          </div>
          <Wave className="-mt-px h-8 w-full text-brand" />
        </header>
        <main id="main" key={pathname} className="page-enter mx-auto w-full max-w-5xl flex-1 px-4 pb-6 pt-1 sm:px-6 lg:py-8">
          <Outlet />
        </main>
        <footer className="hidden border-t border-line px-8 py-4 text-xs text-ink-subtle lg:block">
          {appName} · Built by BAGSGRAPHICS TECHNOLOGIES
        </footer>
      </div>

      <nav aria-label="Tabs" className="fixed inset-x-3 bottom-[max(0.75rem,env(safe-area-inset-bottom))] z-40 lg:hidden">
        <ul ref={bar} className="glass-navy relative isolate mx-auto flex max-w-md justify-around rounded-full px-2">
          <li ref={lens} aria-hidden="true" className="lens pointer-events-none absolute -z-10 rounded-full opacity-0" />
          {tabs.map((t) => (
            <li key={t.to} className="flex-1">
              <NavLink
                to={t.to}
                end={t.end}
                data-no-indicator={t.to === "/report" ? "" : undefined}
                className={({ isActive }) =>
                  cn("press relative flex flex-col items-center gap-0.5 py-2 text-[11px] font-semibold transition-colors duration-300", isActive ? "text-accent-bright" : "text-on-brand-muted")
                }
              >
                {({ isActive }) => (
                  <>
                    {t.to === "/report" ? (
                      <span className="liquid lift magnetic relative -mt-6 grid size-13 place-items-center rounded-full bg-accent text-on-accent ring-4 ring-canvas">
                        <Icon name="plus" className="size-6" weight="bold" />
                      </span>
                    ) : (
                      <Icon name={t.icon} className="size-6" weight={isActive ? "fill" : "regular"} />
                    )}
                    {t.label}
                    {t.to === "/notifications" && count > 0 && (
                      <span className="absolute right-1/4 top-1 rounded-full bg-accent px-1 text-[10px] text-on-accent">{count}</span>
                    )}
                  </>
                )}
              </NavLink>
            </li>
          ))}
          {needsMore && (
            <li className="flex-1">
              <button
                type="button"
                onClick={() => setMoreOpen(true)}
                className="press flex w-full flex-col items-center gap-0.5 py-2 text-[11px] font-semibold text-on-brand-muted"
              >
                <Icon name="more" className="size-6" />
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
