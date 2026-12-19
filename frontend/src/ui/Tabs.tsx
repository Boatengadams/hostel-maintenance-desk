import { useRef } from "react";
import { cn } from "./cn";
import { useSlidingIndicator } from "./useSlidingIndicator";

/**
 * Segmented pills on a navy track (Active / Fixed / Closed). Buttons with aria-pressed: simple and accessible.
 * One coral liquid pill slides between the options (it stretches on the way, then settles).
 */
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
  const track = useRef<HTMLDivElement>(null);
  const pill = useSlidingIndicator(track, value);
  return (
    <div ref={track} role="group" aria-label={label} className="no-scrollbar relative isolate flex w-fit max-w-full gap-1 overflow-x-auto rounded-full bg-brand p-1">
      <span ref={pill} aria-hidden="true" className="liquid pointer-events-none absolute -z-10 rounded-full bg-accent opacity-0" />
      {options.map((o) => (
        <button
          key={o.value}
          type="button"
          aria-pressed={value === o.value}
          onClick={() => onChange(o.value)}
          className={cn(
            "press shrink-0 rounded-full px-4 py-1.5 text-sm font-semibold transition-colors duration-300",
            value === o.value ? "text-on-accent" : "text-on-brand-muted hover:bg-white/8 hover:text-on-brand",
          )}
        >
          {o.label}
          {o.count !== undefined && <span className="ml-1.5 opacity-80">{o.count}</span>}
        </button>
      ))}
    </div>
  );
}
