import { useEffect, useId, useRef, useSyncExternalStore, type ReactNode } from "react";
import { cn } from "./cn";
import { useSheetDrag } from "./useSheetDrag";

const PHONE = "(max-width: 639px)";
function subscribe(cb: () => void) {
  const m = window.matchMedia?.(PHONE);
  m?.addEventListener("change", cb);
  return () => m?.removeEventListener("change", cb);
}
const isPhone = () => window.matchMedia?.(PHONE).matches ?? false;

/**
 * Modal on the native <dialog> (focus trap, Esc and scrim from the browser).
 * On phones it becomes a bottom sheet within thumb reach that can be dragged down to dismiss.
 */
export function Dialog({
  open,
  onClose,
  title,
  description,
  children,
  footer,
}: {
  open: boolean;
  onClose: () => void;
  title: string;
  description?: string;
  children: ReactNode;
  footer?: ReactNode;
}) {
  const ref = useRef<HTMLDialogElement>(null);
  const titleId = useId();
  const descId = useId();
  const phone = useSyncExternalStore(subscribe, isPhone, () => false);
  const drag = useSheetDrag(onClose, phone);
  const downOnScrim = useRef(false);

  useEffect(() => {
    const el = ref.current;
    if (!el) return;
    if (open && !el.open) {
      drag.reset(); // a sheet dismissed by dragging left its offset in place so it didn't flash back
      el.showModal?.();
    }
    if (!open && el.open) el.close?.();
  }, [open, drag]);

  return (
    <dialog
      ref={(el) => {
        ref.current = el;
        drag.attach(el);
      }}
      aria-labelledby={titleId}
      aria-describedby={description ? descId : undefined}
      onCancel={(e) => {
        e.preventDefault();
        onClose();
      }}
      onPointerDown={(e) => {
        downOnScrim.current = e.target === e.currentTarget;
      }}
      onClick={(e) => {
        // Close only for a press that began AND ended on the scrim. A text selection or drag that started
        // inside and ended outside also targets the <dialog>, and must not throw away what was typed.
        if (downOnScrim.current && e.target === e.currentTarget) onClose();
        downOnScrim.current = false;
      }}
      className={cn(
        "border border-line bg-surface p-0 text-ink shadow-pop backdrop:bg-ink/40 backdrop:backdrop-blur-[2px]",
        "m-auto w-[min(32rem,calc(100vw-2rem))] rounded-card",
        "max-sm:mb-0 max-sm:w-full max-sm:max-w-none max-sm:rounded-b-none max-sm:rounded-t-[1.5rem]",
      )}
    >
      {open && (
        <div className="flex max-h-[85vh] flex-col">
          <header className="touch-none border-b border-line px-5 pb-4 pt-3 sm:pt-4" {...drag.handlers}>
            <span aria-hidden="true" className="mx-auto mb-3 block h-1.5 w-10 rounded-full bg-line-strong sm:hidden" />
            <h2 id={titleId} className="text-base font-semibold">
              {title}
            </h2>
            {description && (
              <p id={descId} className="mt-1 text-sm text-ink-muted">
                {description}
              </p>
            )}
          </header>
          <div className="overflow-y-auto px-5 py-4">{children}</div>
          {footer && <footer className="flex justify-end gap-2 border-t border-line px-5 py-3 pb-[max(0.75rem,env(safe-area-inset-bottom))]">{footer}</footer>}
        </div>
      )}
    </dialog>
  );
}
