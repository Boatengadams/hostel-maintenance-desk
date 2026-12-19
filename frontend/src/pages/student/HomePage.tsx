import { Link, Navigate } from "react-router";
import { useQuery } from "@tanstack/react-query";
import { useAuth } from "../../auth/AuthProvider";
import { api, type Page } from "../../lib/api";
import type { TicketSummary } from "../../lib/hmd";
import { TicketCard } from "../../features/tickets/TicketCard";
import { EmptyState, Icon, SkeletonRows } from "../../ui";
import { OnboardingPage } from "./OnboardingPage";
import { useResident } from "./useResident";

/** Students land here; staff are sent to their own start screen. */
export function HomePage() {
  const { user, can } = useAuth();
  const isStudent = can("tickets:report") && !can("tickets:manage");
  const resident = useResident(isStudent);
  const tickets = useQuery({
    queryKey: ["tickets", "mine"],
    queryFn: () => api<Page<TicketSummary>>("/api/tickets/mine", { query: { size: 50 } }),
    enabled: isStudent && !!resident.data,
  });

  if (!isStudent) {
    if (can("tickets:manage")) return <Navigate to="/manage" replace />;
    if (can("jobs:work")) return <Navigate to="/jobs" replace />;
    return <Navigate to="/account" replace />;
  }
  if (resident.isPending) return <SkeletonRows rows={3} />;
  if (resident.data === null) return <OnboardingPage />;

  const active = (tickets.data?.items ?? []).filter((t) => !["CLOSED", "CANCELLED"].includes(t.status));
  const first = user?.fullName.split(" ")[0] ?? "";

  return (
    <div className="flex flex-col gap-6">
      <div>
        <p className="text-sm text-ink-muted">Hello {first}</p>
        <h1 className="text-2xl font-bold tracking-tight">
          {resident.data?.room.hostelName}, Room {resident.data?.room.roomNo}
        </h1>
      </div>

      <Link to="/report" className="liquid lift press relative flex items-center justify-between gap-4 rounded-card bg-accent p-5 text-on-accent shadow-pop">
        <span>
          <span className="block text-lg font-bold">Something broken?</span>
          <span className="text-sm text-on-accent/85">Report it in under two minutes.</span>
        </span>
        <span className="grid size-12 shrink-0 place-items-center rounded-full bg-on-accent text-accent">
          <Icon name="plus" className="size-6" />
        </span>
      </Link>

      <section>
        <div className="mb-3 flex items-center justify-between">
          <h2 className="font-semibold">Open tickets</h2>
          <Link to="/tickets" className="text-sm font-semibold text-accent">
            See all
          </Link>
        </div>
        {tickets.isPending ? (
          <SkeletonRows rows={2} />
        ) : active.length === 0 ? (
          <EmptyState title="Nothing open" description="When you report a fault, you can follow it here." />
        ) : (
          <div className="grid gap-3 sm:grid-cols-2">
            {active.slice(0, 4).map((t) => (
              <TicketCard key={t.id} t={t} href={`/tickets/${t.id}`} />
            ))}
          </div>
        )}
      </section>
    </div>
  );
}
