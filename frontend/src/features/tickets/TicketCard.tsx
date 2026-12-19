import { Link } from "react-router";
import type { TicketSummary } from "../../lib/hmd";
import { formatWhen } from "../../lib/hmd";
import { Badge, Icon } from "../../ui";
import { PriorityBadge, StatusBadge } from "./badges";

export function TicketCard({ t, href, showRoom = false }: { t: TicketSummary; href: string; showRoom?: boolean }) {
  return (
    <Link to={href} className="surface-card lift press block rounded-card border border-line bg-surface p-4 shadow-card transition-colors hover:border-accent/50">
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <p className="font-mono text-xs text-ink-subtle">{t.number}</p>
          <p className="mt-0.5 truncate font-semibold">{t.fault ?? t.category ?? "Being sorted"}{t.spot ? ` · ${t.spot}` : ""}</p>
          <p className="mt-0.5 flex items-center gap-1 text-sm text-ink-muted">
            {showRoom && (
              <>
                <Icon name="pin" className="size-4" /> {t.room.hostel}, {t.room.roomNo} ·{" "}
              </>
            )}
            {formatWhen(t.createdAt)}
          </p>
        </div>
        {t.photoCount > 0 && (
          <span className="flex items-center gap-1 text-xs text-ink-subtle">
            <Icon name="camera" className="size-4" />
            {t.photoCount}
          </span>
        )}
      </div>
      <div className="mt-3 flex flex-wrap gap-1.5">
        {t.meToo > 0 && <Badge>+{t.meToo} same fault</Badge>}
        <StatusBadge status={t.status} />
        <PriorityBadge priority={t.priority} confirmed={t.triageConfirmed} />
        {t.overdue && <Badge tone="danger">Overdue</Badge>}
      </div>
    </Link>
  );
}
