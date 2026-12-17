import { Badge } from "../../ui";
import { priorityLabel, statusLabel, type Priority, type TicketStatus } from "../../lib/hmd";

/** Red and amber are reserved for urgency (design context §7). */
export function PriorityBadge({ priority, confirmed = true }: { priority: Priority | null; confirmed?: boolean }) {
  if (!priority) return <Badge>Sorting…</Badge>;
  const tone = priority === "EMERGENCY" ? "danger" : priority === "HIGH" ? "warning" : "neutral";
  return (
    <Badge tone={tone}>
      {priorityLabel[priority]}
      {!confirmed && <span className="ml-1 font-normal opacity-75">(suggested)</span>}
    </Badge>
  );
}

export function StatusBadge({ status }: { status: TicketStatus }) {
  const tone = status === "FIXED" ? "accent" : status === "CLOSED" ? "success" : status === "CANCELLED" ? "neutral" : status === "OPEN" ? "neutral" : "accent";
  return <Badge tone={tone}>{statusLabel[status]}</Badge>;
}
