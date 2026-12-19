import type { Fault } from "../../lib/hmd";
import { AuthImage } from "../tickets/AuthImage";
import { Icon, cn, iconFor } from "../../ui";

/** The fault's photo when it has one (built-in or uploaded by an admin), otherwise its icon on a tinted tile. */
export function FaultPicture({ fault, className }: { fault: Pick<Fault, "name" | "icon" | "photoUrl">; className?: string }) {
  if (fault.photoUrl?.startsWith("/api/")) {
    return <AuthImage src={fault.photoUrl} alt="" className={cn("object-cover", className)} />;
  }
  if (fault.photoUrl) {
    return <img src={fault.photoUrl} alt="" loading="lazy" decoding="async" className={cn("object-cover", className)} />;
  }
  return (
    <span aria-hidden="true" className={cn("grid place-items-center bg-accent-soft text-accent", className)}>
      <Icon name={iconFor(fault.icon)} className="size-1/2" weight="duotone" />
    </span>
  );
}

const urgency: Record<string, string> = { EMERGENCY: "Emergency", HIGH: "Urgent", MEDIUM: "", LOW: "" };

/** A pickable fault card: picture, name, and a small mark for urgent ones. Toggle button (aria-pressed). */
export function FaultTile({ fault, selected, onToggle, disabled }: { fault: Fault; selected: boolean; onToggle: () => void; disabled?: boolean }) {
  const mark = urgency[fault.defaultPriority];
  return (
    <button
      type="button"
      aria-pressed={selected}
      disabled={disabled && !selected}
      onClick={onToggle}
      className={cn(
        "surface-card lift press group relative flex flex-col overflow-hidden rounded-[1.25rem] border text-left disabled:opacity-40",
        selected ? "border-accent ring-2 ring-accent" : "border-line bg-surface",
      )}
    >
      <FaultPicture fault={fault} className="aspect-[4/3] w-full" />
      <span className="flex flex-1 flex-col gap-1 p-3">
        <span className="text-sm font-semibold leading-snug">{fault.name}</span>
        {mark && <span className={cn("text-xs font-semibold", fault.defaultPriority === "EMERGENCY" ? "text-danger" : "text-warning")}>{mark}</span>}
      </span>
      <span
        aria-hidden="true"
        className={cn(
          "absolute right-2 top-2 grid size-7 place-items-center rounded-full border-2 border-white shadow transition-[scale,background-color] duration-300 [transition-timing-function:var(--ease-spring-bounce)]",
          selected ? "scale-100 bg-accent text-on-accent" : "scale-90 bg-black/25 text-transparent",
        )}
      >
        <Icon name="check" className="size-4" weight="bold" />
      </span>
    </button>
  );
}
