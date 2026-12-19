import { useEffect, useMemo, useRef, useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { useNavigate } from "react-router";
import { useQueryClient } from "@tanstack/react-query";
import { api, errorMessage } from "../../lib/api";
import { applyServerErrors } from "../../lib/forms";
import { hourOn, todayISO, ZONE, type TicketDetail } from "../../lib/hmd";
import { shrinkPhoto } from "../../lib/image";
import { haptic } from "../../lib/haptics";
import { Button, Field, Icon, Input, PageHeader, SuccessDialog, Textarea, cn } from "../../ui";

const schema = z.object({
  description: z.string().trim().min(10, "Describe the fault in a few words (at least 10 characters)").max(1000),
  spot: z.string().trim().min(1, "Say where in the room").max(120),
});

const HOURS = [8, 10, 12, 14, 16];
const MAX_TIMES = 5;
const MAX_PHOTOS = 3;

interface Photo {
  id: string;
  preview: string;
}

/** FR2: one screen, three short parts, made for a phone. */
export function ReportPage() {
  const navigate = useNavigate();
  const qc = useQueryClient();
  const form = useForm<z.infer<typeof schema>>({ resolver: zodResolver(schema) });
  const [photos, setPhotos] = useState<Photo[]>([]);
  const [uploading, setUploading] = useState(false);
  const [times, setTimes] = useState<string[]>([]);
  const [day, setDay] = useState(todayISO(1));
  const [error, setError] = useState<string | null>(null);
  const [done, setDone] = useState<TicketDetail | null>(null);
  // Preview URLs are freed when a photo is removed and when the page closes.
  const previews = useRef(new Set<string>());
  useEffect(() => {
    const urls = previews.current;
    return () => urls.forEach((u) => URL.revokeObjectURL(u));
  }, []);

  const days = useMemo(
    () =>
      Array.from({ length: 7 }, (_, i) => {
        const iso = todayISO(i);
        const label = new Intl.DateTimeFormat("en-GB", { weekday: "short", day: "numeric", timeZone: ZONE }).format(new Date(`${iso}T12:00:00Z`));
        return { iso, label: i === 0 ? "Today" : i === 1 ? "Tomorrow" : label };
      }),
    [],
  );
  const [now] = useState(() => Date.now());

  const toggleTime = (iso: string) => {
    const on = times.includes(iso);
    if (!on && times.length >= MAX_TIMES) return;
    haptic("tick");
    setTimes((ts) => (on ? ts.filter((t) => t !== iso) : [...ts, iso].sort()));
  };

  const addPhotos = async (files: FileList | null) => {
    if (!files) return;
    setError(null);
    setUploading(true);
    try {
      for (const f of Array.from(files).slice(0, MAX_PHOTOS - photos.length)) {
        const small = await shrinkPhoto(f);
        const fd = new FormData();
        fd.append("file", small);
        const res = await api<{ id: string }>("/api/files", { method: "POST", body: fd });
        const preview = URL.createObjectURL(small);
        previews.current.add(preview);
        setPhotos((p) => [...p, { id: res.id, preview }]);
      }
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setUploading(false);
    }
  };

  const submit = form.handleSubmit(async (v) => {
    setError(null);
    if (times.length === 0) return setError("Pick at least one time when you are in the room.");
    try {
      const t = await api<TicketDetail>("/api/tickets", {
        method: "POST",
        body: { ...v, photoFileIds: photos.map((p) => p.id), preferredWindows: times.map((start) => ({ start })) },
      });
      void qc.invalidateQueries({ queryKey: ["tickets"] });
      setDone(t);
    } catch (e) {
      if (!applyServerErrors(e, form.setError)) setError(errorMessage(e));
    }
  });

  const errors = form.formState.errors;
  return (
    <>
      <PageHeader title="Report a fault" description="Takes about two minutes. The hall manager sees it straight away." />
      <form onSubmit={submit} noValidate className="flex max-w-xl flex-col gap-6">
        {error && (
          <p role="alert" className="rounded-control bg-danger-soft px-3 py-2 text-sm text-danger">
            {error}
          </p>
        )}

        <section className="flex flex-col gap-4">
          <h2 className="font-semibold">1. What is wrong?</h2>
          <Field label="Describe the fault" hint="e.g. Sparks from the socket beside my bed" error={errors.description?.message}>
            {(a) => <Textarea {...a} rows={3} {...form.register("description")} />}
          </Field>
          <Field label="Where in the room?" hint="e.g. Socket beside the bed, bathroom tap" error={errors.spot?.message}>
            {(a) => <Input {...a} {...form.register("spot")} />}
          </Field>
        </section>

        <section className="flex flex-col gap-3">
          <h2 className="font-semibold">2. Add a photo (optional)</h2>
          <div className="flex flex-wrap gap-3">
            {photos.map((p, i) => (
              <div key={p.id} className="relative">
                <img src={p.preview} alt={`Photo ${i + 1}`} className="size-24 rounded-control object-cover" />
                <button
                  type="button"
                  aria-label={`Remove photo ${i + 1}`}
                  onClick={() => {
                    URL.revokeObjectURL(p.preview);
                    previews.current.delete(p.preview);
                    setPhotos((ps) => ps.filter((x) => x.id !== p.id));
                  }}
                  className="absolute -right-2 -top-2 grid size-7 place-items-center rounded-full bg-ink text-surface"
                >
                  <Icon name="x" className="size-4" />
                </button>
              </div>
            ))}
            {photos.length < MAX_PHOTOS && (
              <label className="grid size-24 cursor-pointer place-items-center rounded-control border-2 border-dashed border-accent/50 bg-accent-soft text-accent">
                <span className="flex flex-col items-center gap-1 text-xs font-semibold">
                  <Icon name="camera" className="size-6" />
                  {uploading ? "Adding…" : "Add photo"}
                </span>
                <input type="file" accept="image/*" capture="environment" multiple className="sr-only" disabled={uploading} onChange={(e) => addPhotos(e.target.files)} />
              </label>
            )}
          </div>
          <p className="text-xs text-ink-subtle">Photos help sort your report and are sent to an AI service. Please don't photograph people.</p>
        </section>

        <section className="flex flex-col gap-3">
          <h2 className="font-semibold">3. When are you in the room?</h2>
          <p className="-mt-2 text-sm text-ink-muted">Pick up to {MAX_TIMES} two-hour slots.</p>
          <div role="group" aria-label="Day" className="no-scrollbar flex gap-2 overflow-x-auto pb-1">
            {days.map((d) => (
              <button
                key={d.iso}
                type="button"
                aria-pressed={day === d.iso}
                onClick={() => setDay(d.iso)}
                className={cn("shrink-0 rounded-full border px-4 py-1.5 text-sm font-semibold", day === d.iso ? "border-accent bg-accent text-on-accent" : "border-line-strong bg-surface")}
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
                  className={cn(
                    "rounded-control border px-2 py-2.5 text-sm font-semibold disabled:opacity-40",
                    on ? "border-accent bg-accent-soft text-accent" : "border-line-strong bg-surface",
                  )}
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

        <Button type="submit" size="lg" loading={form.formState.isSubmitting} disabled={uploading}>
          Send report
        </Button>
      </form>

      <SuccessDialog
        open={!!done}
        title="Report sent"
        onClose={() => navigate(`/tickets/${done?.id}`)}
        action={
          <Button size="lg" onClick={() => navigate(`/tickets/${done?.id}`)}>
            Follow your ticket
          </Button>
        }
      >
        Your ticket number is <strong className="font-mono text-ink">{done?.number}</strong>. We'll tell you when an artisan is booked.
      </SuccessDialog>
    </>
  );
}
