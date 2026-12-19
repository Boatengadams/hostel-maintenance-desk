/**
 * Liquid glass light that follows the pointer (a labelled web approximation of Apple's Liquid Glass).
 *
 * One passive listener for the whole page, throttled to one write per frame. It only sets CSS variables on the
 * glass surface under the pointer; all drawing and motion is CSS (app.css: .liquid, .glass, .glass-navy, .magnetic):
 *   --mx / --my  pointer position inside the surface (px), where the specular light sits
 *   --lit        0..1, light on or off (fades in CSS)
 *   --tx / --ty  magnetic pull toward the pointer, a few px, for elements marked .magnetic
 *   --px / --py  -0.5..0.5 pointer position across the surface, for .tilt cards
 * Touch: the light blooms under the finger on press and fades after release.
 * Reduced motion: light still follows (it isn't movement), the magnetic pull is off.
 */
const SURFACE = ".liquid, .glass, .glass-navy, .liquid-light";
const PULL = 0.12; // share of the pointer's offset from centre
const MAX_PULL = 4; // px

let current: HTMLElement | null = null;
let frame = 0;
let last: PointerEvent | null = null;
const reduced = typeof matchMedia === "function" ? matchMedia("(prefers-reduced-motion: reduce)") : null;

function release(el: HTMLElement) {
  el.style.setProperty("--lit", "0");
  el.style.setProperty("--tx", "0px");
  el.style.setProperty("--ty", "0px");
  el.style.setProperty("--px", "0");
  el.style.setProperty("--py", "0");
}

function paint() {
  frame = 0;
  const e = last;
  if (!e) return;
  const target = e.target instanceof Element ? (e.target.closest(SURFACE) as HTMLElement | null) : null;
  if (current && current !== target) release(current);
  current = target;
  if (!target) return;
  const r = target.getBoundingClientRect();
  const x = e.clientX - r.left;
  const y = e.clientY - r.top;
  target.style.setProperty("--mx", `${x}px`);
  target.style.setProperty("--my", `${y}px`);
  target.style.setProperty("--lit", "1");
  // -0.5..0.5 across the surface, for the gentle tilt on .tilt cards
  target.style.setProperty("--px", (x / r.width - 0.5).toFixed(3));
  target.style.setProperty("--py", (y / r.height - 0.5).toFixed(3));
  if (target.classList.contains("magnetic") && !reduced?.matches && e.pointerType === "mouse") {
    const clamp = (v: number) => Math.max(-MAX_PULL, Math.min(MAX_PULL, v));
    target.style.setProperty("--tx", `${clamp((x - r.width / 2) * PULL)}px`);
    target.style.setProperty("--ty", `${clamp((y - r.height / 2) * PULL)}px`);
  }
}

function onMove(e: PointerEvent) {
  last = e;
  if (!frame) frame = requestAnimationFrame(paint);
}

function onUp(e: PointerEvent) {
  if (e.pointerType === "mouse") return;
  const el = current;
  // Touch has no hover: let the bloom linger briefly after the finger lifts, then fade.
  if (!el) return;
  setTimeout(() => {
    if (current !== el) return; // another press already took over
    release(el);
    current = null;
  }, 260);
}

function onLeave() {
  if (current) release(current);
  current = null;
}

let installed = false;

export function installLiquidPointer() {
  if (installed || typeof document === "undefined") return;
  installed = true;
  document.addEventListener("pointermove", onMove, { passive: true });
  document.addEventListener("pointerdown", onMove, { passive: true });
  document.addEventListener("pointerup", onUp, { passive: true });
  document.addEventListener("pointercancel", onUp, { passive: true });
  document.documentElement.addEventListener("pointerleave", onLeave, { passive: true });
}
