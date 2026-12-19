import { useMemo, useState } from "react";
import { Link, useNavigate } from "react-router";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { api, errorMessage } from "../../lib/api";
import { hourOn, todayISO, ZONE, type Fault, type SimilarTicket, type TicketDetail } from "../../lib/hmd";
import { haptic } from "../../lib/haptics";
import { FaultPicker } from "../../features/report/FaultPicker";
import { FaultPicture } from "../../features/report/FaultTile";
import { PhotoPicker, type Photo } from "../../features/report/PhotoPicker";
import { SimilarWarning } from "../../features/report/SimilarWarning";
import { Button, Field, Icon, Input, PageHeader, SkeletonRows, SuccessDialog, Textarea, cn } from "../../ui";
import { useResident } from "./useResident";

const HOURS = [8, 10, 12, 14, 16];
const MAX_TIMES = 5;
const MAX_FAULTS = 5;
const STEPS = ["Faults", "Details", "Photos", "When you're in"] as const;
const ELSE = "something-else";

interface Item {
  key: string; // fault id, or ELSE
  fault: Fault | null; // null = "Something else"
  spot: string;
  details: string;
  photos: Photo[];
}

/**
 * FR2, step by step (BAGS, 19 Dec 2026): pick one or more faults from the catalogue (or "Something else"),
 * add where and any details, optional photos, then when you're in. Each fault becomes its own ticket.
 */
export function ReportPage() {
  const navigate = useNavigate();
  const qc = useQueryClient();
  const resident = useResident(true);
  const hostelId = resident.data?.room.hostelId;
  const faults = useQuery({
    queryKey: ["faults", hostelId ?? "none"],
    queryFn: () => api<Fault[]>(`/api/faults${hostelId ? `?hostelId=${hostelId}` : ""}`),
    enabled: resident.isFetched,
  });

  const [step, setStep] = useState(0);
  const [items, setItems] = useState<Item[]>([]);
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

  const toggleFault = (f: Fault) => {
    haptic("tick");
    setItems((xs) => (xs.some((x) => x.key === f.id) ? xs.filter((x) => x.key !== f.id) : [...xs, { key: f.id, fault: f, spot: "", details: "", photos: [] }]));
  };
  const toggleElse = () => {
    haptic("tick");
    setItems((xs) => (xs.some((x) => x.key === ELSE) ? xs.filter((x) => x.key !== ELSE) : [...xs, { key: ELSE, fault: null, spot: "", details: "", photos: [] }]));
  };
  const update = (key: string, patch: Partial<Item>) => setItems((xs) => xs.map((x) => (x.key === key ? { ...x, ...patch } : x)));
  const toggleTime = (iso: string) => {
    const on = times.includes(iso);
    if (!on && times.length >= MAX_TIMES) return;
    haptic("tick");
    setTimes((ts) => (on ? ts.filter((t) => t !== iso) : [...ts, iso].sort()));
  };

  const problems = (x: Item) => ({
    spot: x.spot.trim() ? null : "Say where in the room",
    details: x.fault === null && x.details.trim().length < 10 ? "Describe the fault (at least 10 characters)" : null,
  });
  const stepValid = [
    items.length > 0,
    items.every((x) => !problems(x).spot && !problems(x).details),
    true,
    times.length > 0,
  ];

  const next = () => {
    setTouched(true);
    setError(null);
    if (!stepValid[step]) {
      setError(["Pick at least one fault.", "Fill in the highlighted fields.", "", "Pick at least one time when you are in the room."][step] ?? null);
      return;
    }
    setTouched(false);
    if (step < STEPS.length - 1) {
      setStep(step + 1);
      window.scrollTo({ top: 0, behavior: "smooth" });
    } else {
      void send();
    }
  };

  const send = async () => {
    setSending(true);
    try {
      const created = await api<TicketDetail[]>("/api/tickets/batch", {
        method: "POST",
        body: {
          items: items.map((x) => ({ faultTypeId: x.fault?.id ?? null, spot: x.spot.trim(), description: x.details.trim(), photoFileIds: x.photos.map((p) => p.id) })),
          preferredWindows: times.map((start) => ({ start })),
        },
      });
      void qc.invalidateQueries({ queryKey: ["tickets"] });
      void qc.invalidateQueries({ queryKey: ["faults"] });
      setDone(created);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setSending(false);
    }
  };

  // "Me too" on every picked fault: nothing left to send.
  const allJoined = joined.length > 0 && items.length === 0;
  const reset = () => {
    setItems([]);
    setJoined([]);
    setTimes([]);
    setStep(0);
    setDone(null);
  };

  if (resident.isPending || faults.isPending) return <SkeletonRows rows={4} />;

  return (
    <>
      <PageHeader title="Report a fault" description="Pick what's wrong. The hall manager sees it straight away." />

      {/* progress */}
      <ol aria-label="Steps" className="mb-6 grid grid-cols-4 gap-2">
        {STEPS.map((s, i) => (
          <li key={s} aria-current={i === step ? "step" : undefined} className="flex flex-col gap-1.5">
            <span className={cn("h-1.5 rounded-full transition-colors duration-500", i <= step ? "bg-accent" : "bg-line")} />
            <span className={cn("text-xs font-semibold", i === step ? "text-ink" : "text-ink-subtle")}>{s}</span>
          </li>
        ))}
      </ol>

      {error && (
        <p role="alert" className="mb-4 rounded-control bg-danger-soft px-3 py-2 text-sm text-danger">
          {error}
        </p>
      )}

      <div key={step} className="page-enter">
        {step === 0 && (
          <>
            <h2 className="mb-4 text-lg font-semibold">What's wrong? <span className="text-sm font-normal text-ink-muted">Pick up to {MAX_FAULTS}.</span></h2>
            {faults.data && (
              <FaultPicker
                faults={faults.data}
                selected={items.filter((x) => x.fault).map((x) => x.key)}
                somethingElse={items.some((x) => x.key === ELSE)}
                onToggle={toggleFault}
                onToggleSomethingElse={toggleElse}
                max={MAX_FAULTS}
              />
            )}
          </>
        )}

        {step === 1 && (
          <div className="flex max-w-xl flex-col gap-4">
            <h2 className="text-lg font-semibold">Tell us a bit more</h2>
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
            {items.map((x) => {
              const p = touched ? problems(x) : { spot: null, details: null };
              const label = x.fault?.name ?? "Something else";
              return (
                <section key={x.key} aria-label={label} className="surface-card flex flex-col gap-4 rounded-card border border-line bg-surface p-4">
                  <div className="flex items-center gap-3">
                    {x.fault ? (
                      <FaultPicture fault={x.fault} className="size-14 shrink-0 rounded-xl" />
                    ) : (
                      <span className="grid size-14 shrink-0 place-items-center rounded-xl bg-accent-soft text-accent">
                        <Icon name="question" className="size-7" />
                      </span>
                    )}
                    <div className="min-w-0">
                      <p className="font-semibold">{label}</p>
                      {x.fault?.category && <p className="text-sm text-ink-muted">{x.fault.category}</p>}
                    </div>
                  </div>
                  {x.fault && (
                    <SimilarWarning
                      faultTypeId={x.fault.id}
                      onJoined={(t) => {
                        setJoined((js) => [...js.filter((j) => j.id !== t.id), t]);
                        setItems((xs) => xs.filter((i) => i.key !== x.key));
                      }}
                    />
                  )}
                  <Field label="Where in the room?" hint="e.g. Socket beside the bed, bathroom tap" error={p.spot ?? undefined}>
                    {(a) => <Input {...a} value={x.spot} maxLength={120} onChange={(e) => update(x.key, { spot: e.target.value })} />}
                  </Field>
                  <Field
                    label={x.fault ? "More details (optional)" : "Describe the fault"}
                    hint={x.fault ? "Anything that helps, e.g. it started yesterday, now there's smoke" : "e.g. The mirror on the wardrobe fell and cracked"}
                    error={p.details ?? undefined}
                  >
                    {(a) => <Textarea {...a} rows={2} maxLength={900} value={x.details} onChange={(e) => update(x.key, { details: e.target.value })} />}
                  </Field>
                </section>
              );
            })}
          </div>
        )}

        {step === 2 && (
          <div className="flex max-w-xl flex-col gap-4">
            <h2 className="text-lg font-semibold">Add photos <span className="text-sm font-normal text-ink-muted">(optional)</span></h2>
            <p className="-mt-2 text-sm text-ink-muted">A real photo helps the artisan bring the right parts. Up to 3 for each fault.</p>
            {items.map((x) => (
              <section key={x.key} className="surface-card flex flex-col gap-3 rounded-card border border-line bg-surface p-4">
                <p className="font-semibold">{x.fault?.name ?? "Something else"}</p>
                <PhotoPicker label={x.fault?.name ?? "Something else"} photos={x.photos} onChange={(photos) => update(x.key, { photos })} onError={setError} />
              </section>
            ))}
            <p className="text-xs text-ink-subtle">Photos help sort your report and are sent to an AI service. Please don't photograph people.</p>
          </div>
        )}

        {step === 3 && (
          <div className="flex max-w-xl flex-col gap-3">
            <h2 className="text-lg font-semibold">When are you in the room?</h2>
            <p className="-mt-1 text-sm text-ink-muted">Pick up to {MAX_TIMES} two-hour slots. The same times are used for every fault.</p>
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
          </div>
        )}
      </div>

      {/* step controls: sticky above the phone tab bar */}
      {!allJoined && (
        <div className="glass sticky bottom-24 z-20 mt-8 flex items-center gap-3 rounded-full p-2 lg:bottom-4">
          {step > 0 ? (
            <Button variant="ghost" onClick={() => setStep(step - 1)}>
              Back
            </Button>
          ) : (
            <span className="pl-3 text-sm font-semibold text-ink-muted" aria-live="polite">
              {items.length === 0 ? "Nothing picked yet" : `${items.length} picked`}
            </span>
          )}
          <Button className="ml-auto" size="md" loading={sending} onClick={next}>
            {step === STEPS.length - 1 ? (items.length > 1 ? `Send ${items.length} reports` : "Send report") : "Next"}
          </Button>
        </div>
      )}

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
