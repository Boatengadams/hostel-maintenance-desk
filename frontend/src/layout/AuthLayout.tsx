import { Outlet } from "react-router";
import { Icon } from "../ui";
import { Wave } from "./Wave";

function Mark() {
  return (
    <div className="flex items-center gap-2.5 font-bold tracking-tight">
      <span className="liquid magnetic relative grid size-10 place-items-center rounded-2xl bg-accent text-on-accent">
        <Icon name="tool" className="size-5" weight="bold" />
      </span>
      <span className="leading-tight">
        Hostel <span className="text-accent-bright">Maintenance</span> Desk
      </span>
    </div>
  );
}

/**
 * Sign-in screens. Phones: navy band with the wave edge sweeping into the form.
 * Laptops: navy panel on the left with a floating glass ticket card (the brief's own demo fault), form on the right.
 */
export function AuthLayout() {
  return (
    <div className="min-h-dvh bg-canvas lg:grid lg:grid-cols-[minmax(0,1.05fr)_minmax(0,1fr)] lg:bg-brand">
      {/* Phone header */}
      <div className="text-on-brand lg:hidden">
        <div className="bg-brand px-6 pb-4 pt-8">
          <Mark />
          <p className="mt-5 max-w-xs text-2xl font-bold leading-tight tracking-tight">Report a fault. Know who is coming, and when.</p>
        </div>
        <Wave className="-mt-px h-14 w-full text-brand" />
      </div>

      {/* Laptop panel */}
      <div className="relative hidden overflow-hidden px-12 py-12 text-on-brand lg:flex lg:flex-col lg:justify-between">
        <div aria-hidden="true" className="pointer-events-none absolute -right-24 top-1/3 size-96 rounded-full bg-accent-bright/25 blur-3xl" />
        <div aria-hidden="true" className="pointer-events-none absolute -left-16 bottom-0 size-80 rounded-full bg-[#5b67d6]/30 blur-3xl" />
        <Mark />
        <div className="relative">
          <p className="max-w-md text-4xl font-bold leading-[1.1] tracking-tight">Report a fault in two minutes. Know who is coming, and when.</p>
          <p className="mt-4 max-w-md text-on-brand-muted">For KNUST hostel residents, hall managers and artisans.</p>
          <TicketPreview />
        </div>
        <p className="relative text-xs text-on-brand-muted">Built by BAGSGRAPHICS TECHNOLOGIES</p>
      </div>

      <div className="flex justify-center px-4 pb-10 sm:px-6 lg:items-center lg:rounded-l-[var(--radius-sweep)] lg:bg-canvas lg:py-10">
        <div className="w-full max-w-sm">
          <Outlet />
        </div>
      </div>
    </div>
  );
}

/** Illustration only: a ticket as the student sees it, using the demo case from the group's brief. */
function TicketPreview() {
  return (
    <div aria-hidden="true" className="liquid-light tilt relative mt-10 max-w-sm rounded-[1.75rem] border border-white/15 bg-white/10 p-5 shadow-pop backdrop-blur-xl">
      <div className="flex items-center justify-between text-sm">
        <span className="font-mono text-on-brand-muted">HMD-0042</span>
        <span className="rounded-full bg-accent-bright/20 px-2.5 py-0.5 text-xs font-semibold text-accent-bright">Emergency</span>
      </div>
      <p className="mt-2 text-lg font-semibold leading-snug">Sparks from the socket beside my bed</p>
      <div className="mt-4 flex items-center gap-3 rounded-2xl bg-white/10 p-3">
        <span className="grid size-10 place-items-center rounded-xl bg-white/15">
          <Icon name="clock" className="size-5" />
        </span>
        <div className="text-sm">
          <p className="font-semibold">Electrician booked</p>
          <p className="text-on-brand-muted">Tomorrow, 10:00–12:00</p>
        </div>
      </div>
    </div>
  );
}
