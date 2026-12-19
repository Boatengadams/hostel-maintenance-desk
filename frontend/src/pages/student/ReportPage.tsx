import { useMemo, useState } from "react";
import { Link, useNavigate } from "react-router";
import { useQueryClient } from "@tanstack/react-query";
import { api, errorMessage } from "../../lib/api";
import { hourOn, todayISO, ZONE, type SimilarTicket, type TicketDetail } from "../../lib/hmd";
import { haptic } from "../../lib/haptics";
import { PhotoPicker, type Photo } from "../../features/report/PhotoPicker";
import { SimilarWarning } from "../../features/report/SimilarWarning";
import { Button, Field, Icon, Input, PageHeader, SuccessDialog, Textarea, cn } from "../../ui";

const HOURS = [8, 10, 12, 14, 16];
const MAX_TIMES = 5;
const MAX_FAULTS = 5;

interface Fault {
  key: number;
  description: string;
  spot: string;
  photos: Photo[];
}

let nextKey = 1;
const blank = (): Fault => ({ key: nextKey++, description: "", spot: "", photos: [] });

/**
 * FR2: one screen made for a phone: describe the fault, say where, add photos, say when you're in.
 * "Add another fault" adds a second one to the same report; each becomes its own ticket.
 */
export function ReportPage() {
  const navigate = useNavigate();
  const qc = useQueryClient();
  const [faults, setFaults] = useState<Fault[]>(() => [blank()]);
  const [joined, setJoined] = useState<SimilarTicket[]>([]);
  const [times, setTimes] = useState<string[]>([]);
  const [day, setDay] = useState(todayISO(1));
  const [error, setError] = useState<string | null>(null);
  const [touched, setTouched] = useState(false);
  const [sending, setSending] = useState(false);
  const [done, setDone] = useState<TicketDetail[] | null>(null);
  const [now] = useState(() => Date.now());

  const days = useMemo(
    () =>
      Array.from({ length: 7 }, (_, i) => {
        const iso = todayISO(i);
        const label = new Intl.DateTimeFormat("en-GB", { weekday: "short", day: "numeric", timeZone: ZONE }).format(new Date(`${iso}T12:00:00Z`));
        return { iso, label: i === 0 ? "Today" : i === 1 ? "Tomorrow" : label };
      }),
    [],
  );

  const update = (key: number, patch: Partial<Fault>) => setFaults((fs) => fs.map((f) => (f.key === key ? { ...f, ...patch } : f)));
  const remove = (key: number) => setFaults((fs) => fs.filter((f) => f.key !== key));
  const toggleTime = (iso: string) => {
    const on = times.includes(iso);
    if (!on && times.length >= MAX_TIMES) return;
    haptic("tick");
    setTimes((ts) => (on ? ts.filter((t) => t !== iso) : [...ts, iso].sort()));
  };
  const problems = (f: Fault) => ({
    description: f.description.trim().length < 10 ? "Describe the fault in a few words (at least 10 characters)" : null,
    spot: f.spot.trim() ? null : "Say where in the room",
  });

  const submit = async () => {
    setTouched(true);
    setError(null);
    if (faults.some((f) => problems(f).description || problems(f).spot)) return setError("Fill in the highlighted fields.");
    if (times.length === 0) return setError("Pick at least one time when you are in the room.");
    setSending(true);
    try {
      const created = await api<TicketDetail[]>("/api/tickets/batch", {
        method: "POST",
        body: {
          items: faults.map((f) => ({ description: f.description.trim(), spot: f.spot.trim(), photoFileIds: f.photos.map((p) => p.id) })),
          preferredWindows: times.map((start) => ({ start })),
        },
      });
      void qc.invalidateQueries({ queryKey: ["tickets"] });
      setDone(created);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setSending(false);
    }
  };

  const reset = () => {
    setFaults([blank()]);
    setJoined([]);
    setTimes([]);
    setTouched(false);
    setDone(null);
  };
  const allJoined = joined.length > 0 && faults.length === 0;
  const several = faults.length > 1;

  return (
    <>
      <PageHeader title="Report a fault" description="Takes about two minutes. The hall manager sees it straight away." />
      <div className="flex max-w-xl flex-col gap-6">
        {error && (
          <p role="alert" className="rounded-control bg-danger-soft px-3 py-2 text-sm text-danger">
            {error}
          </p>
        )}

        {joined.map((t) => (
          <p key={t.id} className="rounded-control bg-success-soft px-4 py-3 text-sm text-success">
            You're on {t.number} ({t.fault}). You'll see its progress in My tickets.
          </p>
        ))}
        {allJoined && (
          <Link to="/tickets" className="font-semibold text-accent">
            Go to My tickets
          </Link>
        )}

        {faults.map((f, i) => {
          const p = touched ? problems(f) : { description: null, spot: null };
          const label = several ? `Fault ${i + 1}` : "the fault";
          return (
            <section
              key={f.key}
              aria-label={several ? `Fault ${i + 1}` : "Fault"}
              className={cn("flex flex-col gap-4", several && "surface-card rounded-card border border-line bg-surface p-4")}
            >
              <div className="flex items-center justify-between">
                <h2 className="font-semibold">{several ? `Fault ${i + 1}` : "1. What is wrong?"}</h2>
                {several && (
                  <Button variant="ghost" size="sm" onClick={() => remove(f.key)}>
                    Remove
                  </Button>
                )}
              </div>
              <Field label="Describe the fault" hint="e.g. Sparks from the socket beside my bed" error={p.description ?? undefined}>
                {(a) => <Textarea {...a} rows={3} maxLength={1000} value={f.description} onChange={(e) => update(f.key, { description: e.target.value })} />}
              </Field>
              <SimilarWarning
                text={f.description}
                onJoined={(t) => {
                  setJoined((js) => [...js.filter((j) => j.id !== t.id), t]);
                  remove(f.key);
                }}
              />
              <Field label="Where in the room?" hint="e.g. Socket beside the bed, bathroom tap" error={p.spot ?? undefined}>
                {(a) => <Input {...a} maxLength={120} value={f.spot} onChange={(e) => update(f.key, { spot: e.target.value })} />}
              </Field>
              <div className="flex flex-col gap-3">
                <h3 className="text-sm font-semibold">{several ? "Photos (optional)" : "2. Add a photo (optional)"}</h3>
                <PhotoPicker label={label} photos={f.photos} onChange={(photos) => update(f.key, { photos })} onError={setError} />
              </div>
            </section>
          );
        })}

        {!allJoined && faults.length < MAX_FAULTS && (
          <Button variant="secondary" className="w-fit" onClick={() => setFaults((fs) => [...fs, blank()])}>
            <Icon name="plus" className="size-4" /> Add another fault
          </Button>
        )}
        {!allJoined && <p className="-mt-3 text-xs text-ink-subtle">Photos help sort your report and are sent to an AI service. Please don't photograph people.</p>}

        {!allJoined && (
          <section className="flex flex-col gap-3">
            <h2 className="font-semibold">{several ? "When are you in the room?" : "3. When are you in the room?"}</h2>
            <p className="-mt-2 text-sm text-ink-muted">
              Pick up to {MAX_TIMES} two-hour slots{several ? ". The same times are used for every fault." : "."}
            </p>
            <div role="group" aria-label="Day" className="no-scrollbar flex gap-2 overflow-x-auto pb-1">
              {days.map((d) => (
                <button
                  key={d.iso}
                  type="button"
                  aria-pressed={day === d.iso}
                  onClick={() => setDay(d.iso)}
                  className={cn("press shrink-0 rounded-full border px-4 py-1.5 text-sm font-semibold", day === d.iso ? "border-accent bg-accent text-on-accent" : "border-line-strong bg-surface")}
                >
                  {d.label}
                </button>
              ))}
            </div>
            <div role="group" aria-label="Time" className="grid grid-cols-3 gap-2 sm:grid-cols-5">
              {HOURS.map((h) => {
                const iso = hourOn(day, h);
                const past = new Date(iso).getTime() < now;
                const on = times.includes(iso);
                return (
                  <button
                    key={h}
                    type="button"
                    disabled={past || (!on && times.length >= MAX_TIMES)}
                    aria-pressed={on}
                    onClick={() => toggleTime(iso)}
                    className={cn("press rounded-control border px-2 py-2.5 text-sm font-semibold disabled:opacity-40", on ? "border-accent bg-accent-soft text-accent" : "border-line-strong bg-surface")}
                  >
                    {String(h).padStart(2, "0")}:00–{String(h + 2).padStart(2, "0")}:00
                  </button>
                );
              })}
            </div>
            {times.length > 0 && (
              <ul className="flex flex-wrap gap-2" aria-label="Chosen times">
                {times.map((t) => (
                  <li key={t}>
                    <button type="button" onClick={() => toggleTime(t)} className="flex items-center gap-1 rounded-full bg-accent-soft px-3 py-1 text-xs font-semibold text-accent">
                      {new Intl.DateTimeFormat("en-GB", { weekday: "short", day: "numeric", hour: "2-digit", minute: "2-digit", timeZone: ZONE }).format(new Date(t))}
                      <Icon name="x" className="size-3.5" />
                      <span className="sr-only">remove</span>
                    </button>
                  </li>
                ))}
              </ul>
            )}
          </section>
        )}

        {!allJoined && faults.length > 0 && (
          <Button size="lg" loading={sending} onClick={submit}>
            {several ? `Send ${faults.length} reports` : "Send report"}
          </Button>
        )}
      </div>

      <SuccessDialog
        open={!!done}
        title={done && done.length > 1 ? "Reports sent" : "Report sent"}
        onClose={() => navigate(done?.length === 1 ? `/tickets/${done[0]?.id}` : "/tickets")}
        action={
          <>
            <Button size="lg" onClick={() => navigate(done?.length === 1 ? `/tickets/${done[0]?.id}` : "/tickets")}>
              {done && done.length > 1 ? "See your tickets" : "Follow your ticket"}
            </Button>
            <Button variant="ghost" onClick={reset}>
              Report another fault
            </Button>
          </>
        }
      >
        {done?.length === 1 ? (
          <>
            Your ticket number is <strong className="font-mono text-ink">{done[0]?.number}</strong>. We'll tell you when an artisan is booked.
          </>
        ) : (
          <>
            Your ticket numbers:{" "}
            {done?.map((t, i) => (
              <span key={t.id}>
                {i > 0 && ", "}
                <strong className="font-mono text-ink">{t.number}</strong>
              </span>
            ))}
            . Each fault gets its own artisan.
          </>
        )}
      </SuccessDialog>
    </>
  );
}
