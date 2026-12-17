import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { api, errorMessage, type Page } from "../../lib/api";
import type { TicketSummary } from "../../lib/hmd";
import { TicketCard } from "../../features/tickets/TicketCard";
import { EmptyState, ErrorState, PageHeader, PillTabs, SkeletonRows } from "../../ui";

type Tab = "active" | "fixed" | "closed";

export function MyTicketsPage() {
  const [tab, setTab] = useState<Tab>("active");
  const q = useQuery({ queryKey: ["tickets", "mine"], queryFn: () => api<Page<TicketSummary>>("/api/tickets/mine", { query: { size: 100 } }) });
  const all = q.data?.items ?? [];
  const groups: Record<Tab, TicketSummary[]> = {
    active: all.filter((t) => ["OPEN", "BOOKED", "ON_THE_WAY", "IN_PROGRESS"].includes(t.status)),
    fixed: all.filter((t) => t.status === "FIXED"),
    closed: all.filter((t) => t.status === "CLOSED" || t.status === "CANCELLED"),
  };
  return (
    <>
      <PageHeader title="My tickets" />
      <PillTabs
        label="Show"
        value={tab}
        onChange={setTab}
        options={[
          { value: "active", label: "Active", count: groups.active.length },
          { value: "fixed", label: "To confirm", count: groups.fixed.length },
          { value: "closed", label: "Closed", count: groups.closed.length },
        ]}
      />
      <div className="mt-4">
        {q.isPending ? (
          <SkeletonRows />
        ) : q.isError ? (
          <ErrorState message={errorMessage(q.error)} onRetry={() => q.refetch()} />
        ) : groups[tab].length === 0 ? (
          <EmptyState title={tab === "fixed" ? "Nothing to confirm" : tab === "active" ? "No open tickets" : "No closed tickets yet"} />
        ) : (
          <div className="grid gap-3 sm:grid-cols-2">
            {groups[tab].map((t) => (
              <TicketCard key={t.id} t={t} href={`/tickets/${t.id}`} />
            ))}
          </div>
        )}
      </div>
    </>
  );
}
