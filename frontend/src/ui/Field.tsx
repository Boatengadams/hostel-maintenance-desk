import { forwardRef, useId, type InputHTMLAttributes, type ReactNode, type SelectHTMLAttributes, type TextareaHTMLAttributes } from "react";
import { cn } from "./cn";

const control =
  "w-full rounded-control border bg-surface px-3.5 text-[15px] text-ink placeholder:text-ink-subtle " +
  "disabled:bg-surface-2 disabled:text-ink-subtle";

function borderFor(invalid?: boolean) {
  return invalid ? "border-danger" : "border-line-strong";
}

/** Label + control + hint + error, wired together for screen readers. */
export function Field({
  label,
  hint,
  error,
  children,
}: {
  label: string;
  hint?: string;
  error?: string;
  children: (props: { id: string; "aria-invalid"?: boolean; "aria-describedby"?: string }) => ReactNode;
}) {
  const id = useId();
  const hintId = hint ? `${id}-hint` : undefined;
  const errorId = error ? `${id}-error` : undefined;
  const describedBy = [hintId, errorId].filter(Boolean).join(" ") || undefined;
  return (
    <div className="flex flex-col gap-1.5">
      <label htmlFor={id} className="text-sm font-medium text-ink">
        {label}
      </label>
      {children({ id, "aria-invalid": error ? true : undefined, "aria-describedby": describedBy })}
      {hint && !error && (
        <p id={hintId} className="text-xs text-ink-subtle">
          {hint}
        </p>
      )}
      {error && (
        <p id={errorId} className="text-xs font-medium text-danger">
          {error}
        </p>
      )}
    </div>
  );
}

export const Input = forwardRef<HTMLInputElement, InputHTMLAttributes<HTMLInputElement>>(function Input(
  { className, ...rest },
  ref,
) {
  return <input ref={ref} className={cn(control, "h-12", borderFor(rest["aria-invalid"] === true), className)} {...rest} />;
});

export const Textarea = forwardRef<HTMLTextAreaElement, TextareaHTMLAttributes<HTMLTextAreaElement>>(function Textarea(
  { className, ...rest },
  ref,
) {
  return (
    <textarea ref={ref} className={cn(control, "min-h-24 py-2", borderFor(rest["aria-invalid"] === true), className)} {...rest} />
  );
});

export const Select = forwardRef<HTMLSelectElement, SelectHTMLAttributes<HTMLSelectElement>>(function Select(
  { className, children, ...rest },
  ref,
) {
  return (
    <select ref={ref} className={cn(control, "h-12", borderFor(rest["aria-invalid"] === true), className)} {...rest}>
      {children}
    </select>
  );
});

export const Checkbox = forwardRef<HTMLInputElement, InputHTMLAttributes<HTMLInputElement> & { label: string; description?: string }>(
  function Checkbox({ label, description, className, ...rest }, ref) {
    const id = useId();
    return (
      <div className={cn("flex items-start gap-3", className)}>
        <input ref={ref} id={id} type="checkbox" className="mt-0.5 size-4 rounded border-line-strong accent-accent" {...rest} />
        <label htmlFor={id} className="text-sm">
          <span className="font-medium text-ink">{label}</span>
          {description && <span className="block text-ink-subtle">{description}</span>}
        </label>
      </div>
    );
  },
);
