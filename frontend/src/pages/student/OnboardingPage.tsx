import { useState } from "react";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useNavigate } from "react-router";
import { api, errorMessage } from "../../lib/api";
import type { Hostel, Resident, Room } from "../../lib/hmd";
import { Button, Card, Checkbox, Field, Input, PageHeader, Select, useToast } from "../../ui";

/** First visit (or room change): hostel, room and phone, plus the privacy notice (Act 843). */
export function OnboardingPage({ existing }: { existing?: Resident | null }) {
  const qc = useQueryClient();
  const toast = useToast();
  const navigate = useNavigate();
  const [hostelId, setHostelId] = useState(existing?.room.hostelId ?? "");
  const [block, setBlock] = useState(existing?.room.block ?? "");
  const [roomId, setRoomId] = useState(existing?.room.id ?? "");
  const [phone, setPhone] = useState(existing ? existing.phone.replace(/^\+233/, "0") : "");
  const [notice, setNotice] = useState(!!existing);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const hostels = useQuery({ queryKey: ["hostels"], queryFn: () => api<Hostel[]>("/api/hostels") });
  const rooms = useQuery({ queryKey: ["rooms", hostelId], queryFn: () => api<Room[]>(`/api/hostels/${hostelId}/rooms`), enabled: !!hostelId });
  const blocks = [...new Set((rooms.data ?? []).map((r) => r.block))];

  const save = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    if (!roomId) return setError("Choose your room.");
    if (!existing && !notice) return setError("Please read and accept the privacy notice.");
    setSaving(true);
    try {
      await api("/api/residents/me", { method: "PUT", body: { roomId, phone, noticeAccepted: notice } });
      await qc.invalidateQueries({ queryKey: ["resident"] });
      toast.success(existing ? "Your room was updated." : "You're ready to report faults.");
      navigate("/", { replace: true });
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  return (
    <>
      <PageHeader title={existing ? "Your room" : "Where do you live?"} description="Artisans use this to find you. You can change it when you move." />
      <form onSubmit={save} noValidate className="flex max-w-lg flex-col gap-4">
        {error && (
          <p role="alert" className="rounded-control bg-danger-soft px-3 py-2 text-sm text-danger">
            {error}
          </p>
        )}
        <Field label="Hostel or hall">
          {(a) => (
            <Select {...a} value={hostelId} onChange={(e) => (setHostelId(e.target.value), setBlock(""), setRoomId(""))}>
              <option value="">Choose…</option>
              {hostels.data?.map((h) => (
                <option key={h.id} value={h.id}>
                  {h.name}
                </option>
              ))}
            </Select>
          )}
        </Field>
        <div className="grid grid-cols-2 gap-3">
          <Field label="Block">
            {(a) => (
              <Select {...a} value={block} disabled={!hostelId} onChange={(e) => (setBlock(e.target.value), setRoomId(""))}>
                <option value="">Choose…</option>
                {blocks.map((b) => (
                  <option key={b} value={b}>
                    {b}
                  </option>
                ))}
              </Select>
            )}
          </Field>
          <Field label="Room">
            {(a) => (
              <Select {...a} value={roomId} disabled={!block} onChange={(e) => setRoomId(e.target.value)}>
                <option value="">Choose…</option>
                {rooms.data
                  ?.filter((r) => r.block === block)
                  .map((r) => (
                    <option key={r.id} value={r.id}>
                      {r.roomNo}
                    </option>
                  ))}
              </Select>
            )}
          </Field>
        </div>
        <Field label="Phone (WhatsApp)" hint="So the artisan can reach you, e.g. 024 123 4567">
          {(a) => <Input {...a} type="tel" inputMode="tel" autoComplete="tel" value={phone} onChange={(e) => setPhone(e.target.value)} />}
        </Field>
        {!existing && (
          <Card title="Privacy notice">
            <p className="text-sm text-ink-muted">
              We keep your name, phone, room and fault reports only to get faults fixed. Your hall manager and the artisan booked for a job can see
              them. Photos you add are sent to an AI service to help sort the report, so please don't photograph people. Photos are deleted 12 months
              after a ticket closes. (Data Protection Act, 2012, Act 843.)
            </p>
            <Checkbox className="mt-3" label="I have read this and agree" checked={notice} onChange={(e) => setNotice(e.target.checked)} />
          </Card>
        )}
        <Button type="submit" size="lg" loading={saving}>
          Save
        </Button>
      </form>
    </>
  );
}
