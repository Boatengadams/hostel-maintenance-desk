import { cn } from "./cn";

/** Pill tabs (Active / Fixed / Closed). Uses buttons with aria-pressed: simple and accessible. */
export function PillTabs<T extends string>({
  value,
  options,
  onChange,
  label,
}: {
  value: T;
  options: { value: T; label: string; count?: number }[];
  onChange: (v: T) => void;
  label: string;
}) {
  return (
    <div role="group" aria-label={label} className="no-scrollbar flex gap-2 overflow-x-auto pb-1">
      {options.map((o) => (
        <button
          key={o.value}
          type="button"
          aria-pressed={value === o.value}
          onClick={() => onChange(o.value)}
          className={cn(
            "shrink-0 rounded-full border px-4 py-1.5 text-sm font-semibold transition-colors",
            value === o.value ? "border-accent bg-accent text-on-accent" : "border-accent/40 bg-surface text-accent hover:bg-accent-soft",
          )}
        >
          {o.label}
          {o.count !== undefined && <span className="ml-1.5 opacity-80">{o.count}</span>}
        </button>
      ))}
    </div>
  );
}
