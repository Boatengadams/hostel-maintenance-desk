import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, errorMessage } from "../../lib/api";
import { formatPhone, type Category } from "../../lib/hmd";
import { Badge, Button, Checkbox, Dialog, EmptyState, ErrorState, Field, Input, PageHeader, SkeletonRows, useToast } from "../../ui";

interface Artisan {
  id: string;
  email: string;
  fullName: string;
  phone: string;
  active: boolean;
  trades: string[];
  categoryIds: string[];
}

export function ArtisansPage() {
  const [editing, setEditing] = useState<Artisan | "new" | null>(null);
  const q = useQuery({ queryKey: ["artisans"], queryFn: () => api<Artisan[]>("/api/admin/artisans") });
  return (
    <>
      <PageHeader title="Artisans" description="The tradespeople you can book. Each needs at least one trade." actions={<Button onClick={() => setEditing("new")}>Add artisan</Button>} />
      {q.isPending ? (
        <SkeletonRows />
      ) : q.isError ? (
        <ErrorState message={errorMessage(q.error)} onRetry={() => q.refetch()} />
      ) : q.data.length === 0 ? (
        <EmptyState title="No artisans yet" description="Add your electricians, plumbers and carpenters so you can book them." />
      ) : (
        <ul className="grid gap-3 sm:grid-cols-2">
          {q.data.map((a) => (
            <li key={a.id} className="surface-card rounded-card border border-line bg-surface p-4 shadow-card">
              <div className="flex items-start justify-between gap-2">
                <div>
                  <p className="font-semibold">{a.fullName}</p>
                  <p className="text-sm text-ink-muted">{formatPhone(a.phone)}</p>
                </div>
                {a.active ? <Badge tone="success">Active</Badge> : <Badge>Inactive</Badge>}
              </div>
              <div className="mt-2 flex flex-wrap gap-1">
                {a.trades.map((t) => (
                  <Badge key={t} tone="accent">
                    {t}
                  </Badge>
                ))}
              </div>
              <Button variant="secondary" size="sm" className="mt-3" onClick={() => setEditing(a)}>
                Edit
              </Button>
            </li>
          ))}
        </ul>
      )}
      {editing && <ArtisanDialog artisan={editing === "new" ? null : editing} onClose={() => setEditing(null)} />}
    </>
  );
}

function ArtisanDialog({ artisan, onClose }: { artisan: Artisan | null; onClose: () => void }) {
  const qc = useQueryClient();
  const toast = useToast();
  const cats = useQuery({ queryKey: ["categories"], queryFn: () => api<Category[]>("/api/categories") });
  const [fullName, setFullName] = useState(artisan?.fullName ?? "");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [phone, setPhone] = useState(artisan ? formatPhone(artisan.phone) : "");
  const [trades, setTrades] = useState<string[]>(artisan?.categoryIds ?? []);
  const [active, setActive] = useState(artisan?.active ?? true);
  const save = useMutation({
    mutationFn: () =>
      artisan
        ? api(`/api/admin/artisans/${artisan.id}`, { method: "PUT", body: { fullName, phone, categoryIds: trades, active } })
        : api("/api/admin/artisans", { method: "POST", body: { email, fullName, password, phone, categoryIds: trades } }),
    onSuccess: () => {
      toast.success(artisan ? "Saved." : `${fullName} was added. Share the first password privately.`);
      void qc.invalidateQueries({ queryKey: ["artisans"] });
      onClose();
    },
    onError: (e) => toast.error(errorMessage(e)),
  });
  return (
    <Dialog
      open
      onClose={onClose}
      title={artisan ? `Edit ${artisan.fullName}` : "Add artisan"}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            Cancel
          </Button>
          <Button loading={save.isPending} disabled={trades.length === 0 || !fullName || !phone} onClick={() => save.mutate()}>
            Save
          </Button>
        </>
      }
    >
      <div className="flex flex-col gap-4">
        <Field label="Full name">{(a) => <Input {...a} value={fullName} onChange={(e) => setFullName(e.target.value)} />}</Field>
        {!artisan && (
          <>
            <Field label="Email (for signing in)">{(a) => <Input {...a} type="email" value={email} onChange={(e) => setEmail(e.target.value)} />}</Field>
            <Field label="First password" hint="At least 10 characters. They can change it later.">
              {(a) => <Input {...a} type="password" autoComplete="new-password" value={password} onChange={(e) => setPassword(e.target.value)} />}
            </Field>
          </>
        )}
        <Field label="Phone (WhatsApp)">{(a) => <Input {...a} type="tel" value={phone} onChange={(e) => setPhone(e.target.value)} />}</Field>
        <fieldset className="flex flex-col gap-2">
          <legend className="mb-1 text-sm font-medium">Trades</legend>
          {cats.data?.map((c) => (
            <Checkbox
              key={c.id}
              label={c.name}
              checked={trades.includes(c.id)}
              onChange={(e) => setTrades((ts) => (e.target.checked ? [...ts, c.id] : ts.filter((x) => x !== c.id)))}
            />
          ))}
        </fieldset>
        {artisan && <Checkbox label="Active" description="Inactive artisans can't sign in or be booked." checked={active} onChange={(e) => setActive(e.target.checked)} />}
      </div>
    </Dialog>
  );
}
