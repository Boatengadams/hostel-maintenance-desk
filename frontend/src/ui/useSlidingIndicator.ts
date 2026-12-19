import { useLayoutEffect, useRef, type RefObject } from "react";

/** The active item inside a group: a NavLink sets aria-current, a toggle button sets aria-pressed. */
const ACTIVE = '[aria-current="page"], [aria-pressed="true"]';

interface Box {
  left: number;
  top: number;
  width: number;
  height: number;
}

/**
 * Moves one indicator (a glass or coral pill) to whichever item in `container` is active.
 * Liquid move: on the way it stretches to cover both items and thins slightly, then settles with a small spring,
 * like a drop of liquid flowing between them. Interruptible: a new move starts from where the pill is on screen.
 * Hidden when nothing in the group is active. Reduced motion: it jumps.
 * `watch` re-measures when it changes (the current route or the selected value).
 */
export function useSlidingIndicator<T extends HTMLElement = HTMLSpanElement>(container: RefObject<HTMLElement | null>, watch: unknown, inset = 0) {
  const pill = useRef<T | null>(null);
  const shown = useRef<Box | null>(null);

  useLayoutEffect(() => {
    const host = container.current;
    const el = pill.current;
    if (!host || !el) return;

    const measure = (): Box | null => {
      const item = host.querySelector<HTMLElement>(ACTIVE);
      if (!item || item.dataset.noIndicator !== undefined) return null;
      const h = host.getBoundingClientRect();
      const r = item.getBoundingClientRect();
      return {
        left: r.left - h.left + host.scrollLeft + inset,
        top: r.top - h.top + host.scrollTop + inset,
        width: r.width - inset * 2,
        height: r.height - inset * 2,
      };
    };

    const place = (b: Box) => {
      Object.assign(el.style, { left: `${b.left}px`, top: `${b.top}px`, width: `${b.width}px`, height: `${b.height}px`, opacity: "1", transformOrigin: "0 0" });
    };

    const move = (animate: boolean) => {
      const to = measure();
      if (!to) {
        el.style.opacity = "0";
        shown.current = null;
        return;
      }
      // Start from where the pill really is now (mid-flight included), never from the old target.
      const running = typeof el.getAnimations === "function" ? el.getAnimations() : [];
      const live = running.length ? el.getBoundingClientRect() : null;
      const h = host.getBoundingClientRect();
      const from = live ? { left: live.left - h.left + host.scrollLeft, top: live.top - h.top + host.scrollTop, width: live.width, height: live.height } : shown.current;
      running.forEach((a) => a.cancel());
      place(to);
      shown.current = to;
      const reduce = typeof matchMedia !== "function" || matchMedia("(prefers-reduced-motion: reduce)").matches;
      if (!animate || !from || reduce || typeof el.animate !== "function" || (from.left === to.left && from.top === to.top)) return;

      const horizontal = Math.abs(to.left - from.left) >= Math.abs(to.top - from.top);
      const span = {
        left: Math.min(from.left, to.left),
        top: Math.min(from.top, to.top),
        width: Math.max(from.left + from.width, to.left + to.width) - Math.min(from.left, to.left),
        height: Math.max(from.top + from.height, to.top + to.height) - Math.min(from.top, to.top),
      };
      // Mid-way: stretched across both items and a little thinner across the direction of travel.
      const mid = horizontal
        ? { left: span.left + span.width * 0.08, width: span.width * 0.84, top: to.top + to.height * 0.06, height: to.height * 0.88 }
        : { top: span.top + span.height * 0.08, height: span.height * 0.84, left: to.left + to.width * 0.04, width: to.width * 0.92 };
      // Animate transform only (runs on the compositor, smooth even while React renders): the pill sits at its
      // final box and is drawn from the old box, through the stretched one, back to itself.
      const frame = (b: Box) =>
        `translate(${b.left - to.left}px, ${b.top - to.top}px) scale(${b.width / to.width}, ${b.height / to.height})`;
      el.animate([{ transform: frame(from) }, { transform: frame(mid), offset: 0.42 }, { transform: "none" }], {
        duration: 560,
        easing: "cubic-bezier(0.3, 0.7, 0.25, 1.15)", // fast start, small overshoot at the end
      });
    };

    move(true);
    // Older browsers without ResizeObserver still get the indicator; it just won't follow a resize.
    if (typeof ResizeObserver === "undefined") return;
    // A ResizeObserver fires once as soon as it starts observing; that call (and any resize during a slide) must not
    // cancel the slide. Re-place only when nothing is animating and the target really moved.
    const ro = new ResizeObserver(() => {
      if (typeof el.getAnimations === "function" && el.getAnimations().length) return;
      const to = measure();
      const was = shown.current;
      if (to && was && to.left === was.left && to.top === was.top && to.width === was.width && to.height === was.height) return;
      move(false);
    });
    ro.observe(host);
    return () => ro.disconnect();
  }, [container, watch, inset]);

  return pill;
}
