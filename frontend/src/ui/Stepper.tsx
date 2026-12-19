import { cn } from "./cn";

/** Horizontal progress through named steps; `current` is the index of the step reached. */
export function Stepper({ steps, current, label }: { steps: string[]; current: number; label: string }) {
  return (
    <ol aria-label={label} className="grid gap-1.5" style={{ gridTemplateColumns: `repeat(${steps.length}, minmax(0, 1fr))` }}>
      {steps.map((s, i) => (
        <li key={s} aria-current={i === current ? "step" : undefined} className="flex flex-col gap-1.5">
          <span className="h-1.5 overflow-hidden rounded-full bg-line">
            <span
              className={cn("block h-full origin-left rounded-full bg-accent transition-transform duration-[550ms] [transition-timing-function:var(--ease-spring)]", i <= current ? "scale-x-100" : "scale-x-0")}
              style={{ transitionDelay: `${i * 40}ms` }}
            />
          </span>
          <span className={cn("truncate text-[11px] font-medium", i === current ? "text-ink" : "text-ink-subtle")}>{s}</span>
        </li>
      ))}
    </ol>
  );
}
