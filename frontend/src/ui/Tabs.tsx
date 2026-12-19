import { cn } from "./cn";

/** Segmented pills on a navy track (Active / Fixed / Closed). Buttons with aria-pressed: simple and accessible. */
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
    <div role="group" aria-label={label} className="no-scrollbar flex w-fit max-w-full gap-1 overflow-x-auto rounded-full bg-brand p-1">
      {options.map((o) => (
        <button
          key={o.value}
          type="button"
          aria-pressed={value === o.value}
          onClick={() => onChange(o.value)}
          className={cn(
            "shrink-0 rounded-full px-4 py-1.5 text-sm font-semibold transition-[color,background-color] duration-200",
            value === o.value ? "liquid bg-accent text-on-accent" : "text-on-brand-muted hover:bg-white/8 hover:text-on-brand",
          )}
        >
          {o.label}
          {o.count !== undefined && <span className="ml-1.5 opacity-80">{o.count}</span>}
        </button>
      ))}
    </div>
  );
}
