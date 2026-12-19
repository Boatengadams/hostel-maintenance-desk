import { useEffect, type ReactNode } from "react";
import { haptic } from "../lib/haptics";
import { Dialog } from "./Dialog";

/** The "done" moment after an important action: big check, one line, one main next step. */
export function SuccessDialog({ open, title, children, action, onClose }: { open: boolean; title: string; children?: ReactNode; action: ReactNode; onClose: () => void }) {
  useEffect(() => {
    if (open) haptic("success");
  }, [open]);
  return (
    <Dialog open={open} onClose={onClose} title={title}>
      <div className="flex flex-col items-center gap-4 py-2 text-center">
        <span className="pop-in grid size-20 place-items-center rounded-full bg-success-soft">
          <span className="liquid relative grid size-14 place-items-center rounded-full bg-success text-surface [--liquid-tint:var(--color-success)]">
            <svg viewBox="0 0 24 24" className="size-7" fill="none" stroke="currentColor" strokeWidth="3" aria-hidden="true">
              <path className="check-draw" d="M5 12.5l4.5 4.5L19 7.5" strokeLinecap="round" strokeLinejoin="round" />
            </svg>
          </span>
        </span>
        {children && <div className="text-sm text-ink-muted">{children}</div>}
        <div className="flex w-full flex-col gap-2">{action}</div>
      </div>
    </Dialog>
  );
}
