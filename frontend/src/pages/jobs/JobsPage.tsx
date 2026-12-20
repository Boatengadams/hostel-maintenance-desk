import { useState } from "react";
import { Link } from "react-router";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, errorMessage } from "../../lib/api";
import { haptic } from "../../lib/haptics";
import { formatPhone, formatWindow, todayISO, ZONE, type Priority, type TicketStatus } from "../../lib/hmd";
import { PriorityBadge, StatusBadge } from "../../features/tickets/badges";
import { Button, Dialog, EmptyState, ErrorState, Field, Icon, PageHeader, PillTabs, SkeletonRows, Textarea, useToast } from "../../ui";

interface Job {
  bookingId: string;
  ticketId: string;
  number: string;
  status: TicketStatus;
  visitStart: string;
  visitEnd: string;
  hostel: string;
  block: string;
  roomNo: string;
  spot: string;
  description: string;
  category: string | null;
  priority: Priority | null;
  tools: string | null;
  studentName: string;
  studentPhone: string | null;
  photoCount: number;
}

type Action = "ON_THE_WAY" | "STARTED" | "FIXED" | "CANNOT_ATTEND";

/** FR11/FR12: the day sheet. One big button for the next step; notes where they're required. */
export function JobsPage() {
  const [day, setDay] = useState<"0" | "1" | "2">("0");
  const date = todayISO(Number(day));
  const q = useQuery({ queryKey: ["jobs", date], queryFn: () => api<Job[]>("/api/jobs/day", { query: { date } }) });
  const label = (i: number) =>
    i === 0 ? "Today" : i === 1 ? "Tomorrow" : new Intl.DateTimeFormat("en-GB", { weekday: "short", day: "numeric", timeZone: ZONE }).format(new Date(`${todayISO(i)}T12:00:00Z`));
  return (
    <>
      <PageHeader title="My jobs" />
      <PillTabs
        label="Day"
        value={day}
        onChange={setDay}
        options={[
          { value: "0", label: label(0) },
          { value: "1", label: label(1) },
          { value: "2", label: label(2) },
        ]}
      />
      <div className="mt-4 flex flex-col gap-3">
        {q.isPending ? (
          <SkeletonRows rows={3} />
        ) : q.isError ? (
          <ErrorState message={errorMessage(q.error)} onRetry={() => q.refetch()} />
        ) : q.data.length === 0 ? (
          <EmptyState title="No jobs this day" />
        ) : (
          q.data.map((j) => <JobCard key={j.bookingId} job={j} />)
        )}
      </div>
    </>
  );
}

function JobCard({ job }: { job: Job }) {
  const qc = useQueryClient();
  const toast = useToast();
  const [asking, setAsking] = useState<Action | null>(null);
  const [note, setNote] = useState("");
  const act = useMutation({
    mutationFn: (p: { action: Action; note?: string }) => api(`/api/jobs/${job.bookingId}/status`, { method: "POST", body: p }),
    onSuccess: () => {
      haptic("press");
      setAsking(null);
      setNote("");
      void qc.invalidateQueries({ queryKey: ["jobs"] });
    },
    onError: (e) => toast.error(errorMessage(e)),
  });
  const next: { action: Action; label: string } | null =
    job.status === "BOOKED"
      ? { action: "ON_THE_WAY", label: "I'm on my way" }
      : job.status === "ON_THE_WAY"
        ? { action: "STARTED", label: "Start work" }
        : job.status === "IN_PROGRESS"
          ? { action: "FIXED", label: "Mark as fixed" }
          : null;
  const needsNote = (a: Action) => a === "FIXED" || a === "CANNOT_ATTEND";

  return (
    <article className="surface-card rounded-card border border-line bg-surface p-4 shadow-card">
      <div className="flex items-start justify-between gap-2">
        <div>
          <p className="text-lg font-bold">{formatWindow(job.visitStart, job.visitEnd).split(", ")[1]}</p>
          <p className="flex items-center gap-1 text-sm font-semibold">
            <Icon name="pin" className="size-4 text-accent" /> {job.hostel}, Block {job.block}, Room {job.roomNo}
          </p>
        </div>
        <span className="font-mono text-xs text-ink-subtle">{job.number}</span>
      </div>
      <div className="mt-2 flex flex-wrap gap-1.5">
        <StatusBadge status={job.status} />
        <PriorityBadge priority={job.priority} />
      </div>
      <p className="mt-3 text-sm">
        <strong>{job.category}</strong> · {job.spot}
      </p>
      <p className="text-sm text-ink-muted">{job.description}</p>
      {job.tools && <p className="mt-2 rounded-control bg-surface-2 px-3 py-2 text-sm">Bring: {job.tools}</p>}
      <div className="mt-3 flex flex-wrap items-center gap-x-4 gap-y-1 text-sm">
        <span>{job.studentName}</span>
        {job.studentPhone && (
          <a href={`tel:${job.studentPhone}`} className="font-semibold text-accent">
            Call {formatPhone(job.studentPhone)}
          </a>
        )}
        <Link to={`/tickets/${job.ticketId}`} className="font-semibold text-accent">
          Details{job.photoCount > 0 ? ` and ${job.photoCount} photo${job.photoCount > 1 ? "s" : ""}` : ""}
        </Link>
      </div>
      {next && (
        <div className="mt-4 flex flex-col gap-2">
          <Button size="lg" loading={act.isPending} onClick={() => (needsNote(next.action) ? setAsking(next.action) : act.mutate({ action: next.action }))}>
            {next.label}
          </Button>
          {(job.status === "BOOKED" || job.status === "ON_THE_WAY") && (
            <Button variant="ghost" onClick={() => setAsking("CANNOT_ATTEND")}>
              I can't attend
            </Button>
          )}
        </div>
      )}
      <Dialog
        open={!!asking}
        onClose={() => setAsking(null)}
        title={asking === "FIXED" ? "What did you fix?" : "Why can't you attend?"}
        description={asking === "FIXED" ? "The student will be asked to confirm." : "The hall manager will book again."}
        footer={
          <>
            <Button variant="secondary" onClick={() => setAsking(null)}>
              Back
            </Button>
            <Button loading={act.isPending} disabled={note.trim().length < 3} onClick={() => asking && act.mutate({ action: asking, note })}>
              Send
            </Button>
          </>
        }
      >
        <Field label="Note">{(a) => <Textarea {...a} rows={3} maxLength={500} value={note} onChange={(e) => setNote(e.target.value)} />}</Field>
      </Dialog>
    </article>
  );
}
