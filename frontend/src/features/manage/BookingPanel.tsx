import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ApiError, api, errorMessage } from "../../lib/api";
import { formatPhone, formatWindow, todayISO, ZONE, type Booking, type TicketDetail } from "../../lib/hmd";
import { Button, Card, EmptyState, ErrorState, Icon, SkeletonRows, SuccessDialog, cn, useToast } from "../../ui";

interface FreeWindow {
  start: string;
  end: string;
  studentAvailable: boolean;
}
interface Suggestion {
  artisanId: string;
  name: string;
  trades: string[];
  bookingsNext7Days: number;
  freeWindows: FreeWindow[];
}
interface BookResult {
  booking: Booking;
  whatsAppToStudent: string | null;
  whatsAppToArtisan: string;
}

/** FR9/FR10: pick a day, then an artisan's free 2-hour window. Windows matching the student's times are marked. */
export function BookingPanel({ ticket, current }: { ticket: TicketDetail; current: Booking | null }) {
  const qc = useQueryClient();
  const toast = useToast();
  const [day, setDay] = useState(todayISO(1));
  const [pick, setPick] = useState<{ artisanId: string; start: string } | null>(null);
  const [result, setResult] = useState<BookResult | null>(null);
  const bookable = ticket.triageConfirmed && (ticket.status === "OPEN" || ticket.status === "BOOKED");

  const days = Array.from({ length: 7 }, (_, i) => todayISO(i));
  const sugg = useQuery({
    queryKey: ["suggestions", ticket.id, day],
    queryFn: () => api<Suggestion[]>(`/api/manage/tickets/${ticket.id}/artisan-suggestions`, { query: { date: day } }),
    enabled: bookable,
  });

  const book = useMutation({
    mutationFn: (p: { artisanId: string; start: string }) =>
      api<BookResult>(`/api/manage/tickets/${ticket.id}/booking`, { method: "POST", body: p }),
    onSuccess: (r) => {
      setResult(r);
      setPick(null);
      void qc.invalidateQueries({ queryKey: ["ticket", ticket.id] });
      void qc.invalidateQueries({ queryKey: ["queue"] });
      void qc.invalidateQueries({ queryKey: ["suggestions", ticket.id] });
    },
    onError: (e) => {
      toast.error(errorMessage(e));
      if (e instanceof ApiError && e.code === "slot_taken") void sugg.refetch();
    },
  });

  if (!["OPEN", "BOOKED"].includes(ticket.status)) {
    return current ? (
      <Card title="Visit">
        <p className="text-sm">
          {current.artisanName} · {formatWindow(current.visitStart, current.visitEnd)}
        </p>
      </Card>
    ) : null;
  }

  return (
    <Card title={current ? "Reschedule the visit" : "Book an artisan"}>
      {current && (
        <p className="mb-3 rounded-control bg-accent-soft p-3 text-sm text-accent">
          Booked: <strong>{current.artisanName}</strong> · {formatWindow(current.visitStart, current.visitEnd)}
        </p>
      )}
      {!ticket.triageConfirmed ? (
        <p className="text-sm text-ink-muted">Confirm the category and priority first.</p>
      ) : (
        <>
          <div role="group" aria-label="Day" className="no-scrollbar flex gap-2 overflow-x-auto pb-1">
            {days.map((d, i) => (
              <button
                key={d}
                type="button"
                aria-pressed={day === d}
                onClick={() => (setDay(d), setPick(null))}
                className={cn("shrink-0 rounded-full border px-3.5 py-1.5 text-sm font-semibold", day === d ? "border-accent bg-accent text-on-accent" : "border-line-strong")}
              >
                {i === 0 ? "Today" : new Intl.DateTimeFormat("en-GB", { weekday: "short", day: "numeric", timeZone: ZONE }).format(new Date(`${d}T12:00:00Z`))}
              </button>
            ))}
          </div>
          <p className="mt-2 flex items-center gap-1.5 text-xs text-ink-subtle">
            <span className="size-2 rounded-full bg-accent" /> = the student said they're in
          </p>
          <div className="mt-3 flex flex-col gap-3">
            {sugg.isPending ? (
              <SkeletonRows rows={2} />
            ) : sugg.isError ? (
              <ErrorState message={errorMessage(sugg.error)} onRetry={() => sugg.refetch()} />
            ) : sugg.data.length === 0 ? (
              <EmptyState title={`No active artisan for ${ticket.category}`} description="Add one under Artisans, then come back." />
            ) : (
              sugg.data.map((s) => (
                <div key={s.artisanId} className="rounded-control border border-line p-3">
                  <div className="flex items-baseline justify-between gap-2">
                    <p className="font-semibold">{s.name}</p>
                    <p className="text-xs text-ink-subtle">{s.bookingsNext7Days} visits in the next 7 days</p>
                  </div>
                  <p className="text-xs text-ink-subtle">{s.trades.join(", ")}</p>
                  {s.freeWindows.length === 0 ? (
                    <p className="mt-2 text-sm text-ink-muted">Fully booked this day.</p>
                  ) : (
                    <div role="group" aria-label={`Free times for ${s.name}`} className="mt-2 flex flex-wrap gap-2">
                      {s.freeWindows.map((w) => {
                        const on = pick?.artisanId === s.artisanId && pick.start === w.start;
                        return (
                          <button
                            key={w.start}
                            type="button"
                            aria-pressed={on}
                            onClick={() => setPick({ artisanId: s.artisanId, start: w.start })}
                            className={cn(
                              "flex items-center gap-1.5 rounded-full border px-3 py-1 text-sm font-medium",
                              on ? "border-accent bg-accent text-on-accent" : "border-line-strong hover:border-accent",
                            )}
                          >
                            {w.studentAvailable && <span className={cn("size-2 rounded-full", on ? "bg-on-accent" : "bg-accent")} aria-label="student available" />}
                            {new Intl.DateTimeFormat("en-GB", { hour: "2-digit", minute: "2-digit", timeZone: ZONE }).format(new Date(w.start))}
                          </button>
                        );
                      })}
                    </div>
                  )}
                </div>
              ))
            )}
          </div>
          <Button className="mt-4" size="lg" disabled={!pick} loading={book.isPending} onClick={() => pick && book.mutate(pick)}>
            {current ? "Move the visit" : "Book this visit"}
          </Button>
        </>
      )}

      <SuccessDialog
        open={!!result}
        title="Visit booked"
        onClose={() => setResult(null)}
        action={
          <>
            {result?.whatsAppToStudent && (
              <a href={result.whatsAppToStudent} target="_blank" rel="noreferrer" className="inline-flex h-11 items-center justify-center gap-2 rounded-full bg-[#25d366] font-semibold text-[#06331a]">
                <Icon name="whatsapp" weight="fill" className="size-5" />
                WhatsApp the student
              </a>
            )}
            {result && (
              <a href={result.whatsAppToArtisan} target="_blank" rel="noreferrer" className="inline-flex h-11 items-center justify-center gap-2 rounded-full border border-[#25d366] font-semibold text-[#0a6b38] dark:text-[#5fe08f]">
                <Icon name="whatsapp" className="size-5" />
                WhatsApp {result.booking.artisanName}
              </a>
            )}
            <Button variant="ghost" onClick={() => setResult(null)}>
              Done
            </Button>
          </>
        }
      >
        {result && (
          <>
            {result.booking.artisanName} ({formatPhone(result.booking.artisanPhone)}) on {formatWindow(result.booking.visitStart, result.booking.visitEnd)}. Both have
            been notified in the app.
          </>
        )}
      </SuccessDialog>
    </Card>
  );
}
