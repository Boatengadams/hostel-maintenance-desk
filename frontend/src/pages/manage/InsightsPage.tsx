import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { api, errorMessage } from "../../lib/api";
import { priorityLabel, type Hostel, type Priority } from "../../lib/hmd";
import { Card, EmptyState, ErrorState, PageHeader, PillTabs, Select, SkeletonRows } from "../../ui";

interface Report {
  reported: number;
  closed: number;
  overdueNow: number;
  openByPriority: Record<string, number>;
  byCategory: Record<string, number>;
  avgHoursToBook: number | null;
  avgHoursToFix: number | null;
  avgRating: number | null;
  aiAgreementRate: number | null;
  repeatRooms: { hostel: string; block: string; roomNo: string; tickets: number }[];
}

function Stat({ label, value, hint }: { label: string; value: string; hint?: string }) {
  return (
    <div className="surface-card rounded-card border border-line bg-surface p-4 shadow-card">
      <p className="text-sm text-ink-muted">{label}</p>
      <p className="mt-1 text-3xl font-bold tracking-tight">{value}</p>
      {hint && <p className="mt-0.5 text-xs text-ink-subtle">{hint}</p>}
    </div>
  );
}

const hours = (h: number | null) => (h === null ? "–" : h < 24 ? `${h} h` : `${Math.round((h / 24) * 10) / 10} days`);

/** R6 summary figures for planning. */
export function InsightsPage() {
  const [days, setDays] = useState<"7" | "30" | "90">("30");
  const [hostelId, setHostelId] = useState("");
  const hostels = useQuery({ queryKey: ["hostels"], queryFn: () => api<Hostel[]>("/api/hostels") });
  const q = useQuery({
    queryKey: ["insights", days, hostelId],
    queryFn: () =>
      api<Report>("/api/manage/insights", {
        query: { from: new Date(Date.now() - Number(days) * 86_400_000).toISOString(), hostelId: hostelId || undefined },
      }),
  });

  return (
    <>
      <PageHeader title="Insights" description="What breaks, where, and how fast it gets fixed." />
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <PillTabs
          label="Period"
          value={days}
          onChange={setDays}
          options={[
            { value: "7", label: "7 days" },
            { value: "30", label: "30 days" },
            { value: "90", label: "90 days" },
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
      {q.isPending ? (
        <SkeletonRows rows={4} />
      ) : q.isError ? (
        <ErrorState message={errorMessage(q.error)} onRetry={() => q.refetch()} />
      ) : (
        <div className="flex flex-col gap-4">
          <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
            <Stat label="Reported" value={String(q.data.reported)} />
            <Stat label="Closed" value={String(q.data.closed)} />
            <Stat label="Overdue now" value={String(q.data.overdueNow)} />
            <Stat label="Average rating" value={q.data.avgRating === null ? "–" : `${q.data.avgRating} / 5`} />
            <Stat label="Time to book" value={hours(q.data.avgHoursToBook)} hint="from report to booking" />
            <Stat label="Time to fix" value={hours(q.data.avgHoursToFix)} hint="from report to fixed" />
            <Stat
              label="AI agreement"
              value={q.data.aiAgreementRate === null ? "–" : `${Math.round(q.data.aiAgreementRate * 100)}%`}
              hint="AI suggestions you kept unchanged"
            />
          </div>
          <div className="grid gap-4 lg:grid-cols-2">
            <Card title="Open now, by priority">
              <Bars data={Object.fromEntries(Object.entries(q.data.openByPriority).map(([k, v]) => [k === "UNSORTED" ? "Not sorted" : priorityLabel[k as Priority], v]))} />
            </Card>
            <Card title="Reports by trade">
              {Object.keys(q.data.byCategory).length === 0 ? <EmptyState title="No reports in this period" /> : <Bars data={q.data.byCategory} />}
            </Card>
          </div>
          <Card title="Rooms with repeat faults (3+ in 90 days)">
            {q.data.repeatRooms.length === 0 ? (
              <p className="text-sm text-ink-muted">None. Good news.</p>
            ) : (
              <ul className="divide-y divide-line">
                {q.data.repeatRooms.map((r) => (
                  <li key={`${r.hostel}-${r.roomNo}`} className="flex justify-between py-2 text-sm">
                    <span>
                      {r.hostel}, Block {r.block}, Room {r.roomNo}
                    </span>
                    <span className="font-semibold">{r.tickets} faults</span>
                  </li>
                ))}
              </ul>
            )}
          </Card>
        </div>
      )}
    </>
  );
}

/** Plain horizontal bars: readable on a phone, no chart library to download. */
function Bars({ data }: { data: Record<string, number> }) {
  const max = Math.max(1, ...Object.values(data));
  return (
    <ul className="flex flex-col gap-2.5">
      {Object.entries(data).map(([k, v]) => (
        <li key={k} className="grid grid-cols-[7rem_1fr_2rem] items-center gap-2 text-sm">
          <span className="truncate text-ink-muted">{k}</span>
          <span className="h-3 rounded-full bg-surface-2">
            <span className="block h-3 rounded-full bg-accent" style={{ width: `${(v / max) * 100}%` }} />
          </span>
          <span className="text-right font-semibold tabular-nums">{v}</span>
        </li>
      ))}
    </ul>
  );
}
