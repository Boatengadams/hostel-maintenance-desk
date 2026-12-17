import { useState } from "react";
import { Link } from "react-router";
import { useQuery } from "@tanstack/react-query";
import { api, errorMessage, type Page } from "../../lib/api";
import { formatWhen, type Hostel, type TicketStatus, type TicketSummary } from "../../lib/hmd";
import { PriorityBadge, StatusBadge } from "../../features/tickets/badges";
import { TicketCard } from "../../features/tickets/TicketCard";
import { Badge, EmptyState, ErrorState, PageHeader, PillTabs, Select, SkeletonRows, Table, Td, THead, Th, Tr } from "../../ui";

type View = "todo" | "booked" | "fixed";
const STATUSES: Record<View, TicketStatus[]> = {
  todo: ["OPEN"],
  booked: ["BOOKED", "ON_THE_WAY", "IN_PROGRESS"],
  fixed: ["FIXED"],
};

/** FR7: unsorted first, then most urgent, then oldest; overdue flagged. */
export function QueuePage() {
  const [view, setView] = useState<View>("todo");
  const [hostelId, setHostelId] = useState("");
  const hostels = useQuery({ queryKey: ["hostels"], queryFn: () => api<Hostel[]>("/api/hostels") });
  const q = useQuery({
    queryKey: ["queue", view, hostelId],
    queryFn: () => {
      const qs = new URLSearchParams();
      STATUSES[view].forEach((s) => qs.append("status", s));
      if (hostelId) qs.set("hostelId", hostelId);
      qs.set("size", "100");
      return api<Page<TicketSummary>>(`/api/manage/queue?${qs}`);
    },
  });
  const items = q.data?.items ?? [];
  const overdue = items.filter((t) => t.overdue).length;

  return (
    <>
      <PageHeader title="Fault queue" description="Most urgent first. Sort each fault, then book an artisan." />
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <PillTabs
          label="Show"
          value={view}
          onChange={setView}
          options={[
            { value: "todo", label: "To book" },
            { value: "booked", label: "Booked" },
            { value: "fixed", label: "Awaiting student" },
          ]}
        />
        <div className="w-full sm:w-56">
          <Select aria-label="Hostel" value={hostelId} onChange={(e) => setHostelId(e.target.value)}>
            <option value="">All my hostels</option>
            {hostels.data?.map((h) => (
              <option key={h.id} value={h.id}>
                {h.name}
              </option>
            ))}
          </Select>
        </div>
      </div>
      {overdue > 0 && (
        <p role="status" className="mb-4 rounded-control bg-danger-soft px-4 py-2.5 text-sm font-semibold text-danger">
          {overdue} {overdue === 1 ? "ticket is" : "tickets are"} overdue.
        </p>
      )}
      {q.isPending ? (
        <SkeletonRows />
      ) : q.isError ? (
        <ErrorState message={errorMessage(q.error)} onRetry={() => q.refetch()} />
      ) : items.length === 0 ? (
        <EmptyState title="Nothing here" description={view === "todo" ? "No faults waiting to be booked." : "No tickets in this list."} />
      ) : (
        <>
          <div className="hidden md:block">
            <Table caption="Fault queue">
              <THead>
                <Tr>
                  <Th>Ticket</Th>
                  <Th>Fault</Th>
                  <Th>Room</Th>
                  <Th>Priority</Th>
                  <Th>Reported</Th>
                  <Th>Status</Th>
                </Tr>
              </THead>
              <tbody>
                {items.map((t) => (
                  <Tr key={t.id} className={t.overdue ? "bg-danger-soft/40" : undefined}>
                    <Td>
                      <Link to={`/tickets/${t.id}`} className="font-mono text-sm font-semibold text-accent hover:underline">
                        {t.number}
                      </Link>
                    </Td>
                    <Td>
                      <p className="font-medium">{t.category ?? "Being sorted"}</p>
                      <p className="max-w-56 truncate text-xs text-ink-subtle">{t.spot}</p>
                    </Td>
                    <Td className="whitespace-nowrap">
                      {t.room.hostel}, {t.room.roomNo}
                    </Td>
                    <Td>
                      <PriorityBadge priority={t.priority} confirmed={t.triageConfirmed} />
                    </Td>
                    <Td className="whitespace-nowrap text-ink-muted">{formatWhen(t.createdAt)}</Td>
                    <Td>
                      <div className="flex flex-wrap gap-1">
                        <StatusBadge status={t.status} />
                        {t.overdue && <Badge tone="danger">Overdue</Badge>}
                      </div>
                    </Td>
                  </Tr>
                ))}
              </tbody>
            </Table>
          </div>
          <div className="grid gap-3 md:hidden">
            {items.map((t) => (
              <TicketCard key={t.id} t={t} href={`/tickets/${t.id}`} showRoom />
            ))}
          </div>
        </>
      )}
    </>
  );
}
