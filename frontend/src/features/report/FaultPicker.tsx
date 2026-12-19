import { useDeferredValue, useEffect, useMemo, useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { api } from "../../lib/api";
import type { Fault } from "../../lib/hmd";
import { Icon, Input, cn } from "../../ui";
import { FaultTile } from "./FaultTile";

const norm = (s: string) => s.toLowerCase().replace(/[^a-z0-9/ ]/g, " ").replace(/\s+/g, " ").trim();

/** Local match: every typed word appears in the fault's name or one of its everyday search words. */
export function matchFaults(faults: Fault[], query: string): Fault[] {
  const words = norm(query).split(" ").filter((w) => w.length > 1);
  if (words.length === 0) return faults;
  return faults.filter((f) => {
    const hay = norm([f.name, f.category ?? "", ...f.keywords].join(" "));
    return words.every((w) => hay.includes(w));
  });
}

/** After a short pause, asks the server (keywords, then AI) when nothing in the list matches what was typed. */
function useSuggestions(query: string, enabled: boolean) {
  const [settled, setSettled] = useState("");
  useEffect(() => {
    const t = setTimeout(() => setSettled(query.trim()), 600);
    return () => clearTimeout(t);
  }, [query]);
  return useQuery({
    queryKey: ["faults", "suggest", settled],
    enabled: enabled && settled.length >= 4,
    staleTime: 60_000,
    queryFn: () => api<{ faults: Fault[]; fromAi: boolean }>("/api/faults/suggest", { method: "POST", body: { text: settled } }),
  });
}

export function FaultPicker({
  faults,
  selected,
  somethingElse,
  onToggle,
  onToggleSomethingElse,
  max,
}: {
  faults: Fault[];
  selected: string[];
  somethingElse: boolean;
  onToggle: (f: Fault) => void;
  onToggleSomethingElse: () => void;
  max: number;
}) {
  const [query, setQuery] = useState("");
  const deferred = useDeferredValue(query);
  const matches = useMemo(() => matchFaults(faults, deferred), [faults, deferred]);
  const searching = deferred.trim().length > 0;
  const suggest = useSuggestions(query, searching && matches.length === 0);
  const full = selected.length + (somethingElse ? 1 : 0) >= max;

  const common = useMemo(
    () => faults.filter((f) => f.recentInHall > 0).sort((a, b) => b.recentInHall - a.recentInHall).slice(0, 4),
    [faults],
  );
  const groups = useMemo(() => {
    const m = new Map<string, Fault[]>();
    for (const f of matches) m.set(f.category ?? "Other", [...(m.get(f.category ?? "Other") ?? []), f]);
    return [...m.entries()];
  }, [matches]);

  const tile = (f: Fault) => <FaultTile key={f.id} fault={f} selected={selected.includes(f.id)} onToggle={() => onToggle(f)} disabled={full} />;
  const grid = "grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-4";

  return (
    <div className="flex flex-col gap-6">
      <div className="relative">
        <Icon name="search" className="pointer-events-none absolute left-4 top-1/2 size-5 -translate-y-1/2 text-ink-subtle" />
        <Input
          aria-label="Search faults"
          placeholder="Search, e.g. no current, choked toilet, louvre"
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          className="h-13 rounded-full pl-12"
          type="search"
          enterKeyHint="search"
        />
      </div>

      {!searching && common.length > 0 && (
        <section aria-labelledby="common-h">
          <h3 id="common-h" className="mb-3 flex items-center gap-2 text-sm font-semibold text-ink-muted">
            <Icon name="people" className="size-4" /> Common in your hall lately
          </h3>
          <div className={grid}>{common.map(tile)}</div>
        </section>
      )}

      {searching && matches.length === 0 && (
        <section aria-live="polite" className="flex flex-col gap-3">
          {suggest.isFetching ? (
            <p className="text-sm text-ink-muted">Looking for the closest faults…</p>
          ) : suggest.data && suggest.data.faults.length > 0 ? (
            <>
              <h3 className="text-sm font-semibold text-ink-muted">Did you mean</h3>
              <div className={grid}>{suggest.data.faults.map((f) => faults.find((x) => x.id === f.id) ?? f).map(tile)}</div>
            </>
          ) : (
            <p className="text-sm text-ink-muted">Nothing in the list matches. Choose “Something else” below and describe it.</p>
          )}
        </section>
      )}

      {groups.map(([trade, list]) => (
        <section key={trade} aria-label={trade}>
          <h3 className="mb-3 text-sm font-semibold text-ink-muted">{trade}</h3>
          <div className={grid}>{list.map(tile)}</div>
        </section>
      ))}

      <button
        type="button"
        aria-pressed={somethingElse}
        disabled={full && !somethingElse}
        onClick={onToggleSomethingElse}
        className={cn(
          "surface-card lift press flex items-center gap-4 rounded-[1.25rem] border border-dashed p-4 text-left disabled:opacity-40",
          somethingElse ? "border-accent bg-accent-soft ring-2 ring-accent" : "border-line-strong bg-surface",
        )}
      >
        <span className="grid size-12 shrink-0 place-items-center rounded-2xl bg-accent-soft text-accent">
          <Icon name="question" className="size-6" />
        </span>
        <span>
          <span className="block font-semibold">Something else</span>
          <span className="text-sm text-ink-muted">Not in the list? Describe it in your own words.</span>
        </span>
      </button>
    </div>
  );
}
