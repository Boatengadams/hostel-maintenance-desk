import { useState } from "react";
import { Link, useParams } from "react-router";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ApiError, api, errorMessage } from "../lib/api";
import {
  formatPhone,
  formatWhen,
  formatWindow,
  stepIndex,
  steps,
  statusLabel,
  type Booking,
  type TicketDetail,
  type TicketSummary,
  type Triage,
} from "../lib/hmd";
import { AuthImage } from "../features/tickets/AuthImage";
import { PriorityBadge, StatusBadge } from "../features/tickets/badges";
import { BookingPanel } from "../features/manage/BookingPanel";
import { TriagePanel } from "../features/manage/TriagePanel";
import { Badge, Button, Card, Dialog, ErrorState, Field, Icon, SkeletonRows, StarRating, Stepper, SuccessDialog, Textarea, useToast } from "../ui";

/** 204 = nothing yet; anything else is the body. */
async function maybe<T>(path: string): Promise<T | null> {
  const r = await api<T | undefined>(path);
  return r ?? null;
}

export function TicketPage() {
  const { id = "" } = useParams();
  // Lives on the page, not in the "Is it fixed?" card: confirming closes the ticket, which removes that card.
  const [thanks, setThanks] = useState(false);
  const ticket = useQuery({ queryKey: ["ticket", id], queryFn: () => api<TicketDetail>(`/api/tickets/${id}`) });
  const triage = useQuery({ queryKey: ["ticket", id, "triage"], queryFn: () => maybe<Triage>(`/api/tickets/${id}/triage`), refetchInterval: (q) => (q.state.data ? false : 3000) });
  const booking = useQuery({ queryKey: ["ticket", id, "booking"], queryFn: () => maybe<Booking>(`/api/tickets/${id}/booking`) });

  if (ticket.isPending) return <SkeletonRows rows={4} />;
  if (ticket.isError) {
    const notFound = ticket.error instanceof ApiError && ticket.error.status === 404;
    return <ErrorState message={notFound ? "This ticket doesn't exist or isn't yours to see." : errorMessage(ticket.error)} />;
  }
  const t = ticket.data;
  const tr = triage.data ?? null;
  const b = booking.data ?? null;

  return (
    <div className="flex flex-col gap-4">
      <Link to={t.canManage ? "/manage" : t.viewer === "ARTISAN" ? "/jobs" : "/tickets"} className="flex w-fit items-center gap-1 text-sm font-semibold text-ink-muted hover:text-ink">
        <Icon name="back" className="size-4" /> Back
      </Link>

      <section className="surface-card rounded-card border border-line bg-surface p-5 shadow-card">
        <div className="flex flex-wrap items-center gap-2">
          <span className="font-mono text-sm text-ink-subtle">{t.number}</span>
          <StatusBadge status={t.status} />
          <PriorityBadge priority={t.priority} confirmed={t.triageConfirmed} />
          {t.overdue && <Badge tone="danger">Overdue</Badge>}
          {t.fault && <Badge>{t.fault}</Badge>}
          {t.meToo > 0 && (
            <Badge tone="accent">
              {t.meToo} {t.meToo === 1 ? "other student has" : "other students have"} this too
            </Badge>
          )}
        </div>
        <h1 className="mt-2 text-xl font-bold tracking-tight sm:text-2xl">{t.description}</h1>
        <p className="mt-1 flex items-center gap-1 text-sm text-ink-muted">
          <Icon name="pin" className="size-4" /> {t.room.hostel}, Block {t.room.block}
          {t.viewer === "FOLLOWER" ? " · you said “me too”" : `, Room ${t.room.roomNo} · ${t.spot}`}
        </p>
        <p className="mt-0.5 text-xs text-ink-subtle">
          Reported {formatWhen(t.createdAt)}
          {!t.isReporter && t.reporterName ? ` by ${t.reporterName}` : ""}
          {!t.isReporter && t.reporterPhone ? ` · ${formatPhone(t.reporterPhone)}` : ""}
        </p>
        {t.status !== "CANCELLED" && (
          <div className="mt-5">
            <Stepper steps={steps} current={stepIndex(t.status)} label="Progress" />
          </div>
        )}
      </section>

      {tr?.safetyTip && t.isReporter && ["OPEN", "BOOKED", "ON_THE_WAY"].includes(t.status) && (
        <div role="note" className={`rounded-card p-4 text-sm ${t.priority === "EMERGENCY" ? "bg-danger-soft text-danger" : "bg-warning-soft text-warning"}`}>
          <p className="font-semibold">Stay safe</p>
          <p className="mt-0.5">{tr.safetyTip}</p>
        </div>
      )}

      {b && !t.canManage && (
        <Card title="Your visit">
          <div className="flex items-center gap-3">
            <span className="grid size-12 shrink-0 place-items-center rounded-xl bg-accent-soft font-bold text-accent">
              {b.artisanName
                .split(" ")
                .map((p) => p[0])
                .slice(0, 2)
                .join("")}
            </span>
            <div>
              <p className="font-semibold">{t.isReporter ? `${b.artisanName} is coming` : b.artisanName}</p>
              <p className="text-sm text-ink-muted">{formatWindow(b.visitStart, b.visitEnd)}</p>
            </div>
          </div>
        </Card>
      )}

      {t.isReporter && t.status === "FIXED" && <ConfirmFix ticket={t} onConfirmed={() => setThanks(true)} />}
      <SuccessDialog
        open={thanks}
        title="Thank you"
        onClose={() => setThanks(false)}
        action={
          <Button size="lg" onClick={() => setThanks(false)}>
            Done
          </Button>
        }
      >
        Your rating helps the hall pick good artisans.
      </SuccessDialog>

      {t.canManage && (
        <div className="grid gap-4 lg:grid-cols-2">
          <TriagePanel key={`${t.categoryId}-${t.priority}`} ticket={t} triage={tr} />
          <BookingPanel ticket={t} current={b} />
        </div>
      )}

      {(t.viewer === "MANAGER" || t.viewer === "ARTISAN") && <RoomHistory ticket={t} />}

      {t.photoPositions.length > 0 && (
        <Card title="Photos">
          <div className="flex flex-wrap gap-3">
            {t.photoPositions.map((p) => (
              <AuthImage key={p} src={`/api/tickets/${t.id}/photos/${p}`} alt={`Photo ${p} of the fault`} className="h-40 w-40 rounded-control object-cover" />
            ))}
          </div>
        </Card>
      )}

      {t.preferredWindows.length > 0 && (t.canManage || t.isReporter) && (
        <Card title={t.isReporter ? "Times you said you're in" : "Student is in"}>
          <ul className="flex flex-wrap gap-2">
            {t.preferredWindows.map((w) => (
              <li key={w.start} className="rounded-full bg-surface-2 px-3 py-1 text-sm">
                {formatWindow(w.start, w.end)}
              </li>
            ))}
          </ul>
        </Card>
      )}

      {t.rating && (
        <Card title="Rating">
          <p className="text-sm">
            {"★".repeat(t.rating)}
            <span className="text-line-strong">{"★".repeat(5 - t.rating)}</span> {t.ratingComment && <span className="text-ink-muted">· {t.ratingComment}</span>}
          </p>
        </Card>
      )}

      <Card title="History">
        <ol className="flex flex-col gap-3">
          {t.log.map((e, i) => (
            <li key={i} className="flex gap-3 text-sm">
              <span className="mt-1.5 size-2 shrink-0 rounded-full bg-accent" />
              <div>
                <p className="font-medium">{statusLabel[e.to]}</p>
                <p className="text-ink-subtle">
                  {formatWhen(e.at)} · {e.actor}
                </p>
                {e.note && <p className="text-ink-muted">{e.note}</p>}
              </div>
            </li>
          ))}
        </ol>
      </Card>

      {t.canManage && t.status === "OPEN" && <CancelTicket ticket={t} />}
    </div>
  );
}

/** FR15: confirm with stars, or reopen with a reason. */
function ConfirmFix({ ticket, onConfirmed }: { ticket: TicketDetail; onConfirmed: () => void }) {
  const qc = useQueryClient();
  const toast = useToast();
  const [rating, setRating] = useState(0);
  const [comment, setComment] = useState("");
  const [reopening, setReopening] = useState(false);
  const [why, setWhy] = useState("");
  const refresh = () => void qc.invalidateQueries({ queryKey: ["ticket", ticket.id] });

  const confirm = useMutation({
    mutationFn: () => api(`/api/tickets/${ticket.id}/confirm`, { method: "POST", body: { rating, comment } }),
    onSuccess: () => {
      onConfirmed();
      refresh();
    },
    onError: (e) => toast.error(errorMessage(e)),
  });
  const reopen = useMutation({
    mutationFn: () => api(`/api/tickets/${ticket.id}/reopen`, { method: "POST", body: { comment: why } }),
    onSuccess: () => {
      setReopening(false);
      toast.info("Sent back to the hall manager.");
      refresh();
    },
    onError: (e) => toast.error(errorMessage(e)),
  });

  return (
    <Card title="Is it fixed?">
      <p className="mb-4 text-center text-sm text-ink-muted">Rate the work to close the ticket. It closes by itself after 5 days.</p>
      <StarRating value={rating} onChange={setRating} />
      <div className="mt-4">
        <Field label="Comment (optional)">{(a) => <Textarea {...a} rows={2} maxLength={500} value={comment} onChange={(e) => setComment(e.target.value)} />}</Field>
      </div>
      <div className="mt-4 flex flex-col gap-2">
        <Button size="lg" disabled={rating === 0} loading={confirm.isPending} onClick={() => confirm.mutate()}>
          Yes, it's fixed
        </Button>
        <Button variant="ghost" onClick={() => setReopening(true)}>
          No, it's still faulty
        </Button>
      </div>
      <Dialog
        open={reopening}
        onClose={() => setReopening(false)}
        title="What's still wrong?"
        footer={
          <>
            <Button variant="secondary" onClick={() => setReopening(false)}>
              Cancel
            </Button>
            <Button disabled={why.trim().length < 3} loading={reopen.isPending} onClick={() => reopen.mutate()}>
              Reopen
            </Button>
          </>
        }
      >
        <Field label="Tell the manager">{(a) => <Textarea {...a} rows={3} maxLength={500} value={why} onChange={(e) => setWhy(e.target.value)} />}</Field>
      </Dialog>
    </Card>
  );
}

/** FR18: duplicate, not a fault, or not the hall's job. */
function CancelTicket({ ticket }: { ticket: TicketDetail }) {
  const qc = useQueryClient();
  const toast = useToast();
  const [open, setOpen] = useState(false);
  const [reason, setReason] = useState("");
  const cancel = useMutation({
    mutationFn: () => api(`/api/manage/tickets/${ticket.id}/cancel`, { method: "POST", body: { comment: reason } }),
    onSuccess: () => {
      setOpen(false);
      toast.success("Ticket cancelled. The student was told why.");
      void qc.invalidateQueries({ queryKey: ["ticket", ticket.id] });
      void qc.invalidateQueries({ queryKey: ["queue"] });
    },
    onError: (e) => toast.error(errorMessage(e)),
  });
  return (
    <div>
      <Button variant="ghost" onClick={() => setOpen(true)}>
        Cancel this ticket…
      </Button>
      <Dialog
        open={open}
        onClose={() => setOpen(false)}
        title="Cancel this ticket?"
        description="The student is told the reason. This can't be undone."
        footer={
          <>
            <Button variant="secondary" onClick={() => setOpen(false)}>
              Keep it
            </Button>
            <Button variant="danger" disabled={reason.trim().length < 3} loading={cancel.isPending} onClick={() => cancel.mutate()}>
              Cancel ticket
            </Button>
          </>
        }
      >
        <Field label="Reason" hint="e.g. Duplicate of HMD-0041, or not a fault">
          {(a) => <Textarea {...a} rows={2} maxLength={500} value={reason} onChange={(e) => setReason(e.target.value)} />}
        </Field>
      </Dialog>
    </div>
  );
}

/** Staff only (the server enforces it): earlier faults in the same room, e.g. the third socket fault this term. */
function RoomHistory({ ticket }: { ticket: TicketDetail }) {
  const history = useQuery({
    queryKey: ["ticket", ticket.id, "room-history"],
    queryFn: () => api<TicketSummary[]>(`/api/tickets/${ticket.id}/room-history`),
    retry: false,
  });
  if (!history.data || history.data.length === 0) return null;
  const same = ticket.fault ? history.data.filter((h) => h.fault === ticket.fault).length : 0;
  return (
    <Card title={`Earlier in Room ${ticket.room.roomNo}`}>
      {same > 0 && (
        <p className="mb-3 rounded-control bg-warning-soft px-3 py-2 text-sm font-semibold text-warning">
          {same === 1 ? "This fault happened here once before." : `This fault happened here ${same} times before.`}
        </p>
      )}
      <ul className="flex flex-col divide-y divide-line">
        {history.data.map((h) => (
          <li key={h.id} className="flex items-center justify-between gap-3 py-2 text-sm">
            <span className="min-w-0">
              <span className="font-mono text-xs text-ink-subtle">{h.number}</span>{" "}
              <span className="font-medium">{h.fault ?? h.category ?? "Not sorted"}</span>
              <span className="block text-xs text-ink-subtle">{formatWhen(h.createdAt)}</span>
            </span>
            <StatusBadge status={h.status} />
          </li>
        ))}
      </ul>
    </Card>
  );
}
