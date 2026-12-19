import { useSyncExternalStore } from "react";
import { Link, NavLink, Outlet, useLocation } from "react-router";
import { HmMark, Icon, cn } from "../ui";
import { AuthScene } from "./AuthScene";

/**
 * Sign-in screens (BAGS's floating-glass reference, 19 Dec 2026).
 * Laptops: the scene fills a rounded frame floating over a blurred copy of itself; glass cards float on it, the form
 * sits in the frosted card on the right, and the HM badge sits on the frame's bottom edge.
 * Phones: the scene is a hero with the headline; the form card rises over its bottom edge.
 */
const HEADLINE = ["Report.", "Book.", "Fixed."];

function Headline({ className }: { className?: string }) {
  return (
    <p aria-hidden="true" className={cn("font-semibold leading-[0.95] tracking-[-0.04em] text-white/75", className)}>
      {HEADLINE.map((w, i) => (
        <span key={w} className="word-rise inline-block pr-[0.22em]" style={{ animationDelay: `${250 + i * 140}ms` }}>
          {w}
        </span>
      ))}
    </p>
  );
}

const authLinks = [
  { to: "/login", label: "Sign in", icon: "user" as const },
  { to: "/signup", label: "Create an account", icon: "userPlus" as const },
  {
    to: "/forgot-password",
    label: "Forgot password",
    icon: "settings" as const,
  },
];

function Rail() {
  return (
    <nav
      aria-label="Account"
      className="glass-pill rise-in absolute left-5 top-1/2 flex -translate-y-1/2 flex-col gap-2 rounded-full p-2"
      style={{ animationDelay: "350ms" }}
    >
      {authLinks.map((l) => (
        <NavLink
          key={l.to}
          to={l.to}
          title={l.label}
          className={({ isActive }) =>
            cn("lift press grid size-11 place-items-center rounded-full", isActive ? "bg-brand text-on-brand" : "bg-[#f1f7fd]/75 text-[#262d5c] hover:bg-[#f1f7fd]")
          }
        >
          {({ isActive }) => (
            <>
              <Icon name={l.icon} className="size-5" weight={isActive ? "fill" : "regular"} />
              <span className="sr-only">{l.label}</span>
            </>
          )}
        </NavLink>
      ))}
    </nav>
  );
}

const facts = [
  { icon: "clock" as const, label: "Report", value: "in 2 minutes" },
  { icon: "tool" as const, label: "Booking", value: "artisan + time" },
  { icon: "bell" as const, label: "Updates", value: "live, no refresh" },
];

/** Laptop layout from 1024 px. One tree is rendered at a time, so the form (the Outlet) exists only once. */
const WIDE = "(min-width: 1024px)";
function subscribe(cb: () => void) {
  const m = matchMedia(WIDE);
  m.addEventListener("change", cb);
  return () => m.removeEventListener("change", cb);
}
function useWide() {
  return useSyncExternalStore(
    subscribe,
    () => matchMedia(WIDE).matches,
    () => false,
  );
}

export function AuthLayout() {
  const { pathname } = useLocation();
  const onSignup = pathname.startsWith("/signup");
  const wide = useWide();

  if (!wide) return <PhoneLayout />;

  return (
    <div className="relative grid min-h-dvh place-items-center overflow-hidden bg-[#bfc2dc] px-12 py-16">
      <div aria-hidden="true" className="pointer-events-none absolute inset-0">
        <AuthScene className="size-full scale-110 opacity-80 blur-2xl saturate-[0.6]" />
        <div className="absolute inset-0 bg-white/25" />
      </div>
      <p className="absolute left-12 top-6 text-sm font-semibold uppercase tracking-[0.14em] text-[#262d5c]/80">Hostel Maintenance Desk</p>
      <p className="absolute right-12 top-6 text-sm font-semibold uppercase tracking-[0.14em] text-[#262d5c]/80">KNUST halls</p>
      <p className="absolute bottom-6 left-12 text-sm text-[#262d5c]/80">Built by BAGSGRAPHICS TECHNOLOGIES</p>

      <div className="frame-in relative h-[min(780px,calc(100dvh-8rem))] w-[min(1200px,100%)] rounded-[2.75rem] bg-[#e1edf9]/75 p-2.5 shadow-[0_40px_90px_-40px_rgb(21_26_61/0.6)]">
        <div className="parallax relative size-full overflow-hidden rounded-[2.25rem]">
          <AuthScene className="absolute inset-0 size-full" />

          {/* the form, in the frosted card (first in page order, so Tab reaches it first) */}
          <div className="settle-in absolute bottom-5 right-5 top-24 flex w-[min(400px,36%)] items-end" style={{ animationDelay: "420ms" }}>
            <div className="glass-card max-h-full w-full overflow-y-auto rounded-[1.9rem] p-7">
              <Outlet />
            </div>
          </div>


          {/* top bar */}
          <div className="absolute inset-x-5 top-5 flex items-start justify-between gap-4">
            <Link
              to="/login"
              aria-label="Hostel Maintenance Desk, sign in"
              className="glass-pill lift press rise-in flex items-center gap-2.5 rounded-full py-2 pl-2 pr-5 font-bold tracking-tight text-[#151a3d]"
              style={{ animationDelay: "200ms" }}
            >
              <HmMark className="size-9" />
              <span>
                Hostel <span className="text-[#b82e48]">Maintenance</span> Desk
              </span>
            </Link>
            <ul
              className="glass-pill rise-in hidden items-center divide-x divide-[#151a3d]/10 rounded-full px-2 py-1.5 xl:flex"
              style={{ animationDelay: "280ms" }}
            >
              {facts.map((f) => (
                <li key={f.label} className="flex items-center gap-2.5 px-5">
                  <Icon name={f.icon} className="size-5 text-[#b82e48]" />
                  <span className="leading-tight">
                    <span className="block text-[11px] text-[#474e70]">{f.label}</span>
                    <span className="block text-sm font-semibold text-[#151a3d]">{f.value}</span>
                  </span>
                </li>
              ))}
            </ul>
          </div>

          <Rail />

          {/* headline */}
          <div className="depth-2 pointer-events-none absolute left-28 top-28 max-w-[46%]">
            <Headline className="text-[clamp(4rem,7.2vw,7rem)]" />
          </div>

          {/* bottom-left card */}
          <div className="rise-in absolute bottom-5 left-24 w-[min(370px,34%)]" style={{ animationDelay: "550ms" }}>
            <div className="lift-3d rounded-[1.9rem] bg-[#f1f7fd] p-5 text-[#151a3d] shadow-[0_24px_50px_-30px_rgb(21_26_61/0.6)]">
              <p className="text-lg font-semibold tracking-tight">Faults sorted the moment they're reported</p>
              <p className="mt-1.5 text-sm leading-relaxed text-[#474e70]">
                AI suggests the trade and how urgent it is. Your hall manager always makes the call.
              </p>
              <div className="mt-4 flex items-end justify-between gap-3">
                <p className="leading-none">
                  <span className="text-5xl font-semibold tracking-tight">3</span>
                  <span className="ml-2 text-sm text-[#474e70]">roles, one desk</span>
                </p>
                <div className="flex items-center">
                  {(["user", "inbox", "tool"] as const).map((i, k) => (
                    <span
                      key={i}
                      className={cn("grid size-10 place-items-center rounded-full border-2 border-[#f1f7fd] bg-[#d6e6f5] text-[#262d5c]", k > 0 && "-ml-3")}
                    >
                      <Icon name={i} className="size-5" />
                    </span>
                  ))}
                  <Link
                    to={onSignup ? "/login" : "/signup"}
                    className="lift press ml-2 grid size-10 place-items-center rounded-full bg-[#d6e6f5] text-[#151a3d]"
                    aria-label={onSignup ? "Sign in" : "Create an account"}
                  >
                    <span aria-hidden="true" className="text-lg">
                      ↗
                    </span>
                  </Link>
                </div>
              </div>
            </div>
          </div>

          {/* floating ticket tag on the building */}
          <div
            aria-hidden="true"
            className="depth-3 rise-in pointer-events-none absolute bottom-[34%] left-[49%] hidden 2xl:block"
            style={{ animationDelay: "2600ms" }}
          >
            <div className="glass-pill flex items-center gap-2 rounded-full py-1.5 pl-1.5 pr-4 text-xs font-semibold text-[#151a3d]">
              <span className="grid size-6 place-items-center rounded-full bg-[#0b7a40] text-white">
                <Icon name="check" className="size-3.5" weight="bold" />
              </span>
              HMD-0042 fixed
            </div>
          </div>
        </div>

        {/* HM badge on the frame's bottom edge */}
        <div className="badge-in absolute -bottom-9 left-1/2 -translate-x-1/2">
          <span className="badge-ring lift magnetic grid size-[4.5rem] place-items-center rounded-full bg-brand shadow-[0_18px_40px_-16px_rgb(21_26_61/0.7)]">
            <HmMark tile={false} className="size-10 text-white" />
          </span>
        </div>
      </div>
      <Link
        to={onSignup ? "/login" : "/signup"}
        className="lift press absolute bottom-5 right-12 items-center gap-2 rounded-full border border-[#262d5c]/40 px-5 py-2 text-sm font-semibold text-[#262d5c] flex"
      >
        {onSignup ? "Sign in" : "Create an account"} <span aria-hidden="true">»</span>
      </Link>
    </div>
  );
}

/** Phones and tablets: the scene as a hero, the form card rising over its bottom edge. */
function PhoneLayout() {
  return (
    <div className="min-h-dvh bg-canvas">
      <div className="parallax relative h-[46dvh] min-h-80 overflow-hidden rounded-b-[2.5rem] bg-[#4d5c9e]">
        {/* the scene starts below the headline, so the words sit on open sky (its top colour matches the band) */}
        <AuthScene className="absolute inset-x-0 bottom-0 top-28 h-[calc(100%-7rem)] w-full" />
        <div className="absolute inset-x-4 top-4 flex items-center justify-between">
          <Link to="/login" aria-label="Hostel Maintenance Desk, sign in" className="glass-pill flex items-center gap-2 rounded-full py-1.5 pl-1.5 pr-4 text-sm font-bold tracking-tight text-[#151a3d]">
            <HmMark className="size-8" />
            Hostel Maintenance Desk
          </Link>
        </div>
        <Headline className="absolute left-5 top-[4.6rem] text-[clamp(2.4rem,11.5vw,3.6rem)] text-white/90" />
      </div>
      <div className="relative -mt-8 px-3 pb-10">
        <div className="badge-in absolute -top-8 right-7 z-10">
          <span className="badge-ring grid size-16 place-items-center rounded-full bg-brand shadow-[0_14px_30px_-12px_rgb(21_26_61/0.7)]">
            <HmMark tile={false} className="size-9 text-white" />
          </span>
        </div>
        <div className="settle-in mx-auto max-w-md rounded-[2rem] bg-surface p-6 shadow-pop" style={{ animationDelay: "200ms" }}>
          <Outlet />
        </div>
        <p className="mt-6 text-center text-xs text-ink-subtle">Built by BAGSGRAPHICS TECHNOLOGIES</p>
      </div>
    </div>
  );
}
