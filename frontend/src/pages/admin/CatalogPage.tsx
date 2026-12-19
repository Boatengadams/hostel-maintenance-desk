import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, errorMessage } from "../../lib/api";
import { hallTheme } from "../../lib/hallTheme";
import { priorityLabel, type Category, type Fault, type Hostel, type Priority, type Room } from "../../lib/hmd";
import { FaultPicture } from "../../features/report/FaultTile";
import { matchFaults } from "../../features/report/FaultPicker";
import { Badge, Button, Card, Checkbox, Dialog, ErrorState, Field, Input, PageHeader, PillTabs, Select, SkeletonRows, Table, Td, Textarea, THead, Th, Tr, useToast } from "../../ui";

type Tab = "hostels" | "faults" | "trades" | "times" | "managers";

/** FR16/FR19/NFR6: places, trades, overdue times and manager scope are data, edited here. */
export function CatalogPage() {
  const [tab, setTab] = useState<Tab>("hostels");
  return (
    <>
      <PageHeader title="Hostels & trades" description="Places, fault categories, overdue times and who manages which hostel." />
      <PillTabs
        label="Section"
        value={tab}
        onChange={setTab}
        options={[
          { value: "hostels", label: "Hostels & rooms" },
          { value: "faults", label: "Faults" },
          { value: "trades", label: "Trades" },
          { value: "times", label: "Overdue times" },
          { value: "managers", label: "Managers" },
        ]}
      />
      <div className="mt-4">
        {tab === "hostels" && <Hostels />}
        {tab === "faults" && <Faults />}
        {tab === "trades" && <Trades />}
        {tab === "times" && <Times />}
        {tab === "managers" && <Managers />}
      </div>
    </>
  );
}

function useSave<T>(fn: (v: T) => Promise<unknown>, keys: string[][], done: string) {
  const qc = useQueryClient();
  const toast = useToast();
  return useMutation({
    mutationFn: fn,
    onSuccess: () => {
      toast.success(done);
      keys.forEach((k) => void qc.invalidateQueries({ queryKey: k }));
    },
    onError: (e) => toast.error(errorMessage(e)),
  });
}

function Hostels() {
  const hostels = useQuery({ queryKey: ["admin", "hostels"], queryFn: () => api<Hostel[]>("/api/admin/hostels") });
  const [selected, setSelected] = useState<string>("");
  const [name, setName] = useState("");
  const add = useSave((n: string) => api("/api/admin/hostels", { method: "POST", body: { name: n, active: true } }), [["admin", "hostels"], ["hostels"]], "Hostel added.");
  const hostelId = selected || hostels.data?.[0]?.id || "";
  return (
    <div className="grid gap-4 lg:grid-cols-[18rem_1fr]">
      <Card title="Hostels">
        {hostels.isPending ? (
          <SkeletonRows rows={2} />
        ) : hostels.isError ? (
          <ErrorState message={errorMessage(hostels.error)} />
        ) : (
          <ul className="flex flex-col gap-1">
            {hostels.data.map((h) => (
              <li key={h.id}>
                <button
                  type="button"
                  aria-pressed={h.id === hostelId}
                  onClick={() => setSelected(h.id)}
                  className={`flex w-full items-center justify-between rounded-control px-3 py-2 text-left text-sm ${h.id === hostelId ? "bg-accent-soft font-semibold text-accent" : "hover:bg-surface-2"}`}
                >
                  <span className="flex items-center gap-2">
                    {h.colorPrimary && (
                      <span aria-hidden="true" className="flex">
                        <span className="size-3 rounded-full ring-1 ring-black/10" style={{ background: h.colorPrimary }} />
                        {h.colorSecondary && <span className="-ml-1 size-3 rounded-full ring-1 ring-black/10" style={{ background: h.colorSecondary }} />}
                      </span>
                    )}
                    {h.name}
                  </span>
                  {!h.active && <Badge>Closed</Badge>}
                </button>
              </li>
            ))}
          </ul>
        )}
        <form
          className="mt-4 flex gap-2"
          onSubmit={(e) => {
            e.preventDefault();
            if (name.trim()) add.mutate(name.trim(), { onSuccess: () => setName("") });
          }}
        >
          <Input aria-label="New hostel name" placeholder="New hostel name" value={name} onChange={(e) => setName(e.target.value)} />
          <Button type="submit" loading={add.isPending}>
            Add
          </Button>
        </form>
      </Card>
      {hostelId && (
        <div className="flex flex-col gap-4">
          {hostels.data?.find((h) => h.id === hostelId) && <HallColours key={hostelId} hall={hostels.data.find((h) => h.id === hostelId)!} />}
          <Rooms hostelId={hostelId} />
        </div>
      )}
    </div>
  );
}

/** Each hall's own colours: students in that hall see the app in them. Readable shades are derived automatically. */
function HallColours({ hall }: { hall: Hostel }) {
  const [on, setOn] = useState(!!hall.colorPrimary);
  const [primary, setPrimary] = useState(hall.colorPrimary ?? "#151a3d");
  const [secondary, setSecondary] = useState(hall.colorSecondary ?? "");
  const save = useSave(
    () =>
      api(`/api/admin/hostels/${hall.id}`, {
        method: "PUT",
        body: { name: hall.name, area: hall.area, active: hall.active, colorPrimary: on ? primary : null, colorSecondary: on && secondary ? secondary : null },
      }),
    [["admin", "hostels"], ["hostels"]],
    "Hall colours saved.",
  );
  const t = hallTheme(primary, secondary || null).light;
  return (
    <Card title={`${hall.name} colours`}>
      <p className="mb-4 text-sm text-ink-muted">Students in this hall see the app in its colours. Shades are adjusted automatically so text stays readable.</p>
      <Checkbox label="Use the house colours (navy and coral) instead" checked={!on} onChange={(e) => setOn(!e.target.checked)} />
      {on && (
        <div className="mt-4 flex flex-wrap items-end gap-4">
          <Field label="Main colour">{(a) => <input {...a} type="color" value={primary} onChange={(e) => setPrimary(e.target.value)} className="h-11 w-20 cursor-pointer rounded-control border border-line-strong bg-surface p-1" />}</Field>
          <Field label="Second colour (optional)">
            {(a) => (
              <span className="flex items-center gap-2">
                <input {...a} type="color" value={secondary || "#ffffff"} onChange={(e) => setSecondary(e.target.value)} className="h-11 w-20 cursor-pointer rounded-control border border-line-strong bg-surface p-1" />
                {secondary && (
                  <Button variant="ghost" size="sm" onClick={() => setSecondary("")}>
                    Remove
                  </Button>
                )}
              </span>
            )}
          </Field>
          {/* Preview: the header band, a highlight on it, and a button, as the students will see them */}
          <div aria-label="Preview" className="flex items-center gap-3 rounded-full py-2 pl-4 pr-2" style={{ background: t["--color-brand"] }}>
            <span className="text-sm font-bold text-white">
              Hostel <span style={{ color: t["--color-accent-bright"] }}>Maintenance</span> Desk
            </span>
            <span className="rounded-full px-3 py-1 text-xs font-semibold" style={{ background: t["--color-accent"], color: t["--color-on-accent"] }}>
              Report
            </span>
          </div>
        </div>
      )}
      <div className="mt-4">
        <Button loading={save.isPending} onClick={() => save.mutate(undefined)}>
          Save colours
        </Button>
      </div>
    </Card>
  );
}

function Rooms({ hostelId }: { hostelId: string }) {
  const rooms = useQuery({ queryKey: ["admin", "rooms", hostelId], queryFn: () => api<Room[]>(`/api/admin/hostels/${hostelId}/rooms`) });
  const [block, setBlock] = useState("A");
  const [from, setFrom] = useState(1);
  const [to, setTo] = useState(10);
  const [capacity, setCapacity] = useState(4);
  const addRange = useSave(
    () => api(`/api/admin/hostels/${hostelId}/rooms/range`, { method: "POST", body: { block, from, to, capacity } }),
    [["admin", "rooms", hostelId], ["rooms", hostelId]],
    "Rooms added.",
  );
  const toggle = useSave(
    (r: Room) => api(`/api/admin/rooms/${r.id}`, { method: "PUT", body: { capacity: r.capacity, active: !r.active } }),
    [["admin", "rooms", hostelId]],
    "Room updated.",
  );
  return (
    <Card title="Rooms">
      <form
        className="mb-4 grid grid-cols-2 gap-3 sm:grid-cols-5 sm:items-end"
        onSubmit={(e) => {
          e.preventDefault();
          addRange.mutate(undefined);
        }}
      >
        <Field label="Block">{(a) => <Input {...a} value={block} onChange={(e) => setBlock(e.target.value)} />}</Field>
        <Field label="From no.">{(a) => <Input {...a} type="number" min={1} value={from} onChange={(e) => setFrom(Number(e.target.value))} />}</Field>
        <Field label="To no.">{(a) => <Input {...a} type="number" min={1} value={to} onChange={(e) => setTo(Number(e.target.value))} />}</Field>
        <Field label="Beds">{(a) => <Input {...a} type="number" min={1} max={20} value={capacity} onChange={(e) => setCapacity(Number(e.target.value))} />}</Field>
        <Button type="submit" loading={addRange.isPending}>
          Add rooms
        </Button>
      </form>
      {rooms.isPending ? (
        <SkeletonRows rows={3} />
      ) : (
        <div className="flex flex-wrap gap-2">
          {rooms.data?.map((r) => (
            <button
              key={r.id}
              type="button"
              title={r.active ? "Click to close this room" : "Click to reopen this room"}
              onClick={() => toggle.mutate(r)}
              className={`rounded-full border px-3 py-1 text-sm ${r.active ? "border-line-strong" : "border-dashed border-line-strong text-ink-subtle line-through"}`}
            >
              {r.roomNo}
            </button>
          ))}
          {rooms.data?.length === 0 && <p className="text-sm text-ink-muted">No rooms yet. Add a block above.</p>}
        </div>
      )}
    </Card>
  );
}

/** The fault catalogue students pick from: name, trade, usual urgency, search words, icon and photo. */
function Faults() {
  const faults = useQuery({ queryKey: ["admin", "faults"], queryFn: () => api<Fault[]>("/api/admin/faults") });
  const [editing, setEditing] = useState<Fault | "new" | null>(null);
  const [query, setQuery] = useState("");
  const list = faults.data ? matchFaults(faults.data, query) : [];
  return (
    <Card title="Faults students pick from" actions={<Button size="sm" onClick={() => setEditing("new")}>Add fault</Button>}>
      <p className="mb-3 text-sm text-ink-muted">
        Picking a fault sets the trade and usual urgency. The student's details and photos can only raise the urgency. Search words are the everyday
        words students type (e.g. “no current”).
      </p>
      <Input aria-label="Search faults" placeholder="Search faults" value={query} onChange={(e) => setQuery(e.target.value)} className="mb-3" />
      {faults.isPending ? (
        <SkeletonRows />
      ) : faults.isError ? (
        <ErrorState message={errorMessage(faults.error)} />
      ) : (
        <ul className="grid gap-2 sm:grid-cols-2">
          {list.map((f) => (
            <li key={f.id}>
              <button
                type="button"
                onClick={() => setEditing(f)}
                className="lift press flex w-full items-center gap-3 rounded-control border border-line bg-surface p-2 text-left hover:border-accent/50"
              >
                <FaultPicture fault={f} className="size-14 shrink-0 rounded-lg" />
                <span className="min-w-0 flex-1">
                  <span className="block truncate text-sm font-semibold">{f.name}</span>
                  <span className="block text-xs text-ink-muted">
                    {f.category} · {priorityLabel[f.defaultPriority]}
                    {f.photoUrl ? "" : " · no photo yet"}
                  </span>
                </span>
                {!f.active && <Badge>Hidden</Badge>}
              </button>
            </li>
          ))}
        </ul>
      )}
      {editing && <FaultDialog fault={editing === "new" ? null : editing} onClose={() => setEditing(null)} />}
    </Card>
  );
}

const PRIORITIES: Priority[] = ["EMERGENCY", "HIGH", "MEDIUM", "LOW"];

function FaultDialog({ fault, onClose }: { fault: Fault | null; onClose: () => void }) {
  const cats = useQuery({ queryKey: ["admin", "categories"], queryFn: () => api<Category[]>("/api/admin/categories") });
  const qc = useQueryClient();
  const toast = useToast();
  const [name, setName] = useState(fault?.name ?? "");
  const [categoryId, setCategoryId] = useState(fault?.categoryId ?? "");
  const [priority, setPriority] = useState<Priority>(fault?.defaultPriority ?? "MEDIUM");
  const [keywords, setKeywords] = useState(fault?.keywords.join(", ") ?? "");
  const [icon, setIcon] = useState(fault?.icon ?? "tool");
  const [credit, setCredit] = useState(fault?.photoCredit ?? "");
  const [order, setOrder] = useState(fault?.sortOrder ?? 500);
  const [active, setActive] = useState(fault?.active ?? true);
  const [current, setCurrent] = useState(fault);
  const refresh = () => {
    void qc.invalidateQueries({ queryKey: ["admin", "faults"] });
    void qc.invalidateQueries({ queryKey: ["faults"] });
  };
  const save = useMutation({
    mutationFn: () => {
      const body = {
        name,
        categoryId,
        defaultPriority: priority,
        keywords: keywords.split(",").map((k) => k.trim()).filter(Boolean),
        icon,
        photoCredit: credit,
        sortOrder: order,
        active,
      };
      return current ? api<Fault>(`/api/admin/faults/${current.id}`, { method: "PUT", body }) : api<Fault>("/api/admin/faults", { method: "POST", body });
    },
    onSuccess: (f) => {
      toast.success("Fault saved.");
      setCurrent(f);
      refresh();
    },
    onError: (e) => toast.error(errorMessage(e)),
  });
  const photo = useMutation({
    mutationFn: (file: File | null) => {
      if (!current) throw new Error("Save the fault first.");
      if (!file) return api<Fault>(`/api/admin/faults/${current.id}/photo`, { method: "DELETE" });
      const fd = new FormData();
      fd.append("file", file);
      return api<Fault>(`/api/admin/faults/${current.id}/photo`, { method: "POST", body: fd });
    },
    onSuccess: (f) => {
      setCurrent(f);
      refresh();
    },
    onError: (e) => toast.error(errorMessage(e)),
  });
  return (
    <Dialog
      open
      onClose={onClose}
      title={current ? `Edit ${current.name}` : "Add fault"}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            Close
          </Button>
          <Button loading={save.isPending} disabled={!name.trim() || !categoryId} onClick={() => save.mutate()}>
            Save
          </Button>
        </>
      }
    >
      <div className="flex flex-col gap-4">
        <Field label="Fault name" hint="As students would say it, e.g. Toilet blocked or overflowing">
          {(a) => <Input {...a} value={name} maxLength={80} onChange={(e) => setName(e.target.value)} />}
        </Field>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Trade">
            {(a) => (
              <Select {...a} value={categoryId} onChange={(e) => setCategoryId(e.target.value)}>
                <option value="">Choose…</option>
                {cats.data?.filter((c) => c.active).map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.name}
                  </option>
                ))}
              </Select>
            )}
          </Field>
          <Field label="Usual urgency">
            {(a) => (
              <Select {...a} value={priority} onChange={(e) => setPriority(e.target.value as Priority)}>
                {PRIORITIES.map((p) => (
                  <option key={p} value={p}>
                    {priorityLabel[p]}
                  </option>
                ))}
              </Select>
            )}
          </Field>
        </div>
        <Field label="Search words" hint="Comma-separated everyday words, e.g. no current, light off">
          {(a) => <Textarea {...a} rows={2} value={keywords} onChange={(e) => setKeywords(e.target.value)} />}
        </Field>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Icon (shown when there's no photo)" hint="e.g. toilet, plug, door, fan">
            {(a) => <Input {...a} value={icon} maxLength={30} onChange={(e) => setIcon(e.target.value)} />}
          </Field>
          <Field label="Order in the list">{(a) => <Input {...a} type="number" value={order} onChange={(e) => setOrder(Number(e.target.value))} />}</Field>
        </div>
        <Checkbox label="Show to students" checked={active} onChange={(e) => setActive(e.target.checked)} />
        <div className="flex items-start gap-4 border-t border-line pt-4">
          <FaultPicture fault={{ name, icon, photoUrl: current?.photoUrl ?? null }} className="size-24 shrink-0 rounded-xl" />
          <div className="flex flex-1 flex-col gap-2">
            {current ? (
              <>
                <label className="press w-fit cursor-pointer rounded-full border border-line-strong px-4 py-2 text-sm font-semibold">
                  {photo.isPending ? "Uploading…" : current.photoUrl ? "Replace photo" : "Upload photo"}
                  <input type="file" accept="image/jpeg,image/png,image/webp" className="sr-only" onChange={(e) => photo.mutate(e.target.files?.[0] ?? null)} />
                </label>
                {current.photoUrl?.startsWith("/api/") && (
                  <Button variant="ghost" size="sm" className="w-fit" onClick={() => photo.mutate(null)}>
                    Remove uploaded photo
                  </Button>
                )}
              </>
            ) : (
              <p className="text-sm text-ink-muted">Save the fault first, then add its photo.</p>
            )}
            <Field label="Photo credit and licence" hint="Use your own photos or free-licence ones, e.g. Photo: Ama K., own work">
              {(a) => <Input {...a} value={credit} maxLength={300} onChange={(e) => setCredit(e.target.value)} />}
            </Field>
          </div>
        </div>
      </div>
    </Dialog>
  );
}

function Trades() {
  const cats = useQuery({ queryKey: ["admin", "categories"], queryFn: () => api<Category[]>("/api/admin/categories") });
  const [editing, setEditing] = useState<Category | "new" | null>(null);
  return (
    <Card title="Trades and keywords" actions={<Button size="sm" onClick={() => setEditing("new")}>Add trade</Button>}>
      <p className="mb-3 text-sm text-ink-muted">Keywords sort reports when the AI is unavailable. The last trade in the list catches everything else.</p>
      {cats.isPending ? (
        <SkeletonRows />
      ) : (
        <Table caption="Trades">
          <THead>
            <Tr>
              <Th>Trade</Th>
              <Th>Keywords</Th>
              <Th>Status</Th>
              <Th>
                <span className="sr-only">Actions</span>
              </Th>
            </Tr>
          </THead>
          <tbody>
            {cats.data?.map((c) => (
              <Tr key={c.id}>
                <Td className="font-medium">{c.name}</Td>
                <Td className="max-w-md text-ink-muted">{c.keywords.join(", ") || "–"}</Td>
                <Td>{c.active ? <Badge tone="success">Active</Badge> : <Badge>Off</Badge>}</Td>
                <Td className="text-right">
                  <Button variant="ghost" size="sm" onClick={() => setEditing(c)}>
                    Edit
                  </Button>
                </Td>
              </Tr>
            ))}
          </tbody>
        </Table>
      )}
      {editing && <TradeDialog cat={editing === "new" ? null : editing} onClose={() => setEditing(null)} />}
    </Card>
  );
}

function TradeDialog({ cat, onClose }: { cat: Category | null; onClose: () => void }) {
  const [name, setName] = useState(cat?.name ?? "");
  const [keywords, setKeywords] = useState(cat?.keywords.join(", ") ?? "");
  const [order, setOrder] = useState(cat?.sortOrder ?? 100);
  const [active, setActive] = useState(cat?.active ?? true);
  const save = useSave(
    () => {
      const body = { name, keywords: keywords.split(",").map((k) => k.trim()).filter(Boolean), active, sortOrder: order };
      return cat ? api(`/api/admin/categories/${cat.id}`, { method: "PUT", body }) : api("/api/admin/categories", { method: "POST", body });
    },
    [["admin", "categories"], ["categories"]],
    "Trade saved.",
  );
  return (
    <Dialog
      open
      onClose={onClose}
      title={cat ? `Edit ${cat.name}` : "Add trade"}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            Cancel
          </Button>
          <Button loading={save.isPending} disabled={!name.trim()} onClick={() => save.mutate(undefined, { onSuccess: onClose })}>
            Save
          </Button>
        </>
      }
    >
      <div className="flex flex-col gap-4">
        <Field label="Name">{(a) => <Input {...a} value={name} onChange={(e) => setName(e.target.value)} />}</Field>
        <Field label="Keywords" hint="Comma-separated, e.g. tap, pipe, leak">
          {(a) => <Input {...a} value={keywords} onChange={(e) => setKeywords(e.target.value)} />}
        </Field>
        <Field label="Order in lists">{(a) => <Input {...a} type="number" value={order} onChange={(e) => setOrder(Number(e.target.value))} />}</Field>
        <Checkbox label="Active" checked={active} onChange={(e) => setActive(e.target.checked)} />
      </div>
    </Dialog>
  );
}

interface Sla {
  priority: Priority;
  hours: number;
  keywords: string[];
}

function Times() {
  const slas = useQuery({ queryKey: ["admin", "sla"], queryFn: () => api<Sla[]>("/api/admin/sla") });
  const save = useSave((s: Sla) => api(`/api/admin/sla/${s.priority}`, { method: "PUT", body: { hours: s.hours, keywords: s.keywords } }), [["admin", "sla"]], "Saved. Applies to tickets sorted from now on.");
  return (
    <Card title="When is a ticket overdue?">
      {slas.isPending ? (
        <SkeletonRows rows={4} />
      ) : (
        <ul className="flex flex-col gap-4">
          {slas.data?.map((s) => (
            <SlaRow key={s.priority} sla={s} onSave={(v) => save.mutate(v)} saving={save.isPending} />
          ))}
        </ul>
      )}
    </Card>
  );
}

function SlaRow({ sla, onSave, saving }: { sla: Sla; onSave: (s: Sla) => void; saving: boolean }) {
  const [hours, setHours] = useState(sla.hours);
  const [kw, setKw] = useState(sla.keywords.join(", "));
  return (
    <li className="grid gap-3 rounded-control border border-line p-3 sm:grid-cols-[8rem_7rem_1fr_auto] sm:items-end">
      <p className="font-semibold">{priorityLabel[sla.priority]}</p>
      <Field label="Hours">{(a) => <Input {...a} type="number" min={1} value={hours} onChange={(e) => setHours(Number(e.target.value))} />}</Field>
      <Field label="Keywords for this priority">{(a) => <Input {...a} value={kw} onChange={(e) => setKw(e.target.value)} />}</Field>
      <Button variant="secondary" loading={saving} onClick={() => onSave({ ...sla, hours, keywords: kw.split(",").map((k) => k.trim()).filter(Boolean) })}>
        Save
      </Button>
    </li>
  );
}

interface Manager {
  id: string;
  email: string;
  fullName: string;
  enabled: boolean;
  hostelIds: string[];
}

function Managers() {
  const managers = useQuery({ queryKey: ["admin", "managers"], queryFn: () => api<Manager[]>("/api/admin/managers") });
  const hostels = useQuery({ queryKey: ["admin", "hostels"], queryFn: () => api<Hostel[]>("/api/admin/hostels") });
  const [adding, setAdding] = useState(false);
  const setScope = useSave(
    (v: { id: string; hostelIds: string[] }) => api(`/api/admin/managers/${v.id}/hostels`, { method: "PUT", body: { hostelIds: v.hostelIds } }),
    [["admin", "managers"]],
    "Hostels updated.",
  );
  const name = (id: string) => hostels.data?.find((h) => h.id === id)?.name ?? "?";
  return (
    <Card title="Hall managers" actions={<Button size="sm" onClick={() => setAdding(true)}>Add manager</Button>}>
      <p className="mb-3 text-sm text-ink-muted">A manager sees and acts only on the hostels ticked here.</p>
      {managers.isPending ? (
        <SkeletonRows />
      ) : (
        <ul className="flex flex-col gap-3">
          {managers.data?.map((m) => (
            <li key={m.id} className="rounded-control border border-line p-3">
              <p className="font-semibold">{m.fullName}</p>
              <p className="text-sm text-ink-subtle">{m.email}</p>
              <div className="mt-2 flex flex-wrap gap-3">
                {hostels.data?.map((h) => (
                  <Checkbox
                    key={h.id}
                    label={h.name}
                    checked={m.hostelIds.includes(h.id)}
                    onChange={(e) =>
                      setScope.mutate({ id: m.id, hostelIds: e.target.checked ? [...m.hostelIds, h.id] : m.hostelIds.filter((x) => x !== h.id) })
                    }
                  />
                ))}
              </div>
              {m.hostelIds.length === 0 && <p className="mt-1 text-xs text-warning">No hostels yet: this manager sees nothing.</p>}
              <span className="sr-only">Manages {m.hostelIds.map(name).join(", ")}</span>
            </li>
          ))}
        </ul>
      )}
      {adding && <ManagerDialog hostels={hostels.data ?? []} onClose={() => setAdding(false)} />}
    </Card>
  );
}

function ManagerDialog({ hostels, onClose }: { hostels: Hostel[]; onClose: () => void }) {
  const [fullName, setFullName] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [hostelId, setHostelId] = useState("");
  const save = useSave(
    () => api("/api/admin/managers", { method: "POST", body: { fullName, email, password, hostelIds: hostelId ? [hostelId] : [] } }),
    [["admin", "managers"]],
    "Manager added. Share the first password privately.",
  );
  return (
    <Dialog
      open
      onClose={onClose}
      title="Add hall manager"
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            Cancel
          </Button>
          <Button loading={save.isPending} onClick={() => save.mutate(undefined, { onSuccess: onClose })}>
            Add
          </Button>
        </>
      }
    >
      <div className="flex flex-col gap-4">
        <Field label="Full name">{(a) => <Input {...a} value={fullName} onChange={(e) => setFullName(e.target.value)} />}</Field>
        <Field label="Email">{(a) => <Input {...a} type="email" value={email} onChange={(e) => setEmail(e.target.value)} />}</Field>
        <Field label="First password" hint="At least 10 characters.">
          {(a) => <Input {...a} type="password" autoComplete="new-password" value={password} onChange={(e) => setPassword(e.target.value)} />}
        </Field>
        <Field label="Hostel">
          {(a) => (
            <Select {...a} value={hostelId} onChange={(e) => setHostelId(e.target.value)}>
              <option value="">Choose later</option>
              {hostels.map((h) => (
                <option key={h.id} value={h.id}>
                  {h.name}
                </option>
              ))}
            </Select>
          )}
        </Field>
      </div>
    </Dialog>
  );
}
