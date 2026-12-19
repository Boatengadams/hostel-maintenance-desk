import { useCallback, useEffect, useRef } from "react";
import { haptic } from "../lib/haptics";

/**
 * Drag-to-dismiss for a bottom sheet, following Apple's fluid-interface rules:
 * 1:1 tracking from the grab point, rubber-band past the top, velocity projection on release
 * (decide by where the flick is GOING, not where it stopped), spring with the finger's velocity
 * handed off, and fully interruptible (grab it again mid-flight and it follows from where it is).
 * Writes transform directly (no React state per frame).
 */
const DAMPING = 0.8; // momentum-driven interaction: a little bounce is earned
const RESPONSE = 0.3; // Apple's drawer/sheet value

export function project(velocity: number, rate = 0.998) {
  return ((velocity / 1000) * rate) / (1 - rate);
}

/**
 * Velocity at release, from the last ~100 ms of movement only (a slow press then a quick flick is a flick).
 * A finger that stopped before lifting has ~zero velocity.
 */
export function releaseVelocity(samples: { t: number; y: number }[], now: number, window = 100): number {
  const last = samples[samples.length - 1];
  if (!last || now - last.t > window) return 0;
  const recent = samples.filter((p) => last.t - p.t <= window);
  const first = recent[0] ?? last;
  const dt = (last.t - first.t) / 1000;
  return dt <= 0 ? 0 : (last.y - first.y) / dt;
}

export function rubberband(over: number, dimension: number, c = 0.55) {
  return (over * dimension * c) / (dimension + c * Math.abs(over));
}

export function useSheetDrag(onDismiss: () => void, enabled: boolean) {
  const sheet = useRef<HTMLElement | null>(null);
  const y = useRef(0);
  const raf = useRef(0);
  const drag = useRef<{ startY: number; startOffset: number; samples: { t: number; y: number }[] } | null>(null);

  const apply = useCallback(
    (v: number) => {
      y.current = v;
      if (sheet.current) sheet.current.style.transform = v === 0 ? "" : `translate3d(0, ${v}px, 0)`;
    },
    [],
  );

  /** Damped spring from the current value and velocity to the target. */
  const springTo = useCallback(
    (target: number, velocity: number, done?: () => void) => {
      cancelAnimationFrame(raf.current);
      const k = (2 * Math.PI / RESPONSE) ** 2;
      const c = (4 * Math.PI * DAMPING) / RESPONSE;
      let x = y.current;
      let v = velocity;
      let last = performance.now();
      const step = (now: number) => {
        const dt = Math.min(0.032, (now - last) / 1000);
        last = now;
        const a = -k * (x - target) - c * v;
        v += a * dt;
        x += v * dt;
        apply(x);
        if (Math.abs(x - target) < 0.5 && Math.abs(v) < 5) {
          apply(target);
          done?.();
          return;
        }
        raf.current = requestAnimationFrame(step);
      };
      raf.current = requestAnimationFrame(step);
    },
    [apply],
  );

  useEffect(() => () => cancelAnimationFrame(raf.current), []);

  const onPointerDown = useCallback(
    (e: React.PointerEvent) => {
      if (!enabled || e.button !== 0) return;
      cancelAnimationFrame(raf.current); // interrupt: start from where it is right now
      (e.currentTarget as HTMLElement).setPointerCapture(e.pointerId);
      drag.current = { startY: e.clientY, startOffset: y.current, samples: [{ t: performance.now(), y: e.clientY }] };
    },
    [enabled],
  );

  const onPointerMove = useCallback(
    (e: React.PointerEvent) => {
      const d = drag.current;
      if (!d) return;
      const raw = d.startOffset + (e.clientY - d.startY);
      const h = sheet.current?.offsetHeight ?? 400;
      apply(raw >= 0 ? raw : rubberband(raw, h));
      d.samples.push({ t: performance.now(), y: e.clientY });
      if (d.samples.length > 12) d.samples.shift();
    },
    [apply],
  );

  const onPointerUp = useCallback(() => {
    const d = drag.current;
    drag.current = null;
    if (!d) return;
    const velocity = releaseVelocity(d.samples, performance.now()); // px/s, positive = downward
    const h = sheet.current?.offsetHeight ?? 400;
    const projected = y.current + project(velocity);
    if (projected > h * 0.5) {
      haptic("tick");
      springTo(h + 40, velocity, onDismiss); // stays off-screen; reset() clears it on the next open
    } else {
      springTo(0, velocity);
    }
  }, [onDismiss, springTo]);

  /** Callback ref: give it the element that moves. */
  const attach = useCallback((el: HTMLElement | null) => {
    sheet.current = el;
  }, []);

  /** Put the sheet back at rest (call before showing it again). */
  const reset = useCallback(() => {
    cancelAnimationFrame(raf.current);
    apply(0);
  }, [apply]);

  return { attach, reset, handlers: { onPointerDown, onPointerMove, onPointerUp, onPointerCancel: onPointerUp } };
}
