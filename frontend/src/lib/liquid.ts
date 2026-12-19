/**
 * Pointer tracking for the lift animations.
 *
 * One passive listener for the whole page, throttled to one write per frame. It only sets CSS variables on the
 * element under the pointer; all motion is CSS (app.css: .lift, .lift-3d, .parallax):
 *   --mx / --my  pointer position inside the element (px)
 *   --lit        0..1, pointer over it or not (a .lift-3d card rises by this)
 *   --tx / --ty  magnetic pull toward the pointer, a few px, for elements marked .magnetic
 *   --px / --py  -0.5..0.5 pointer position across the element: card tilt and scene parallax
 * Touch: values follow the finger while pressed and reset shortly after release.
 * Reduced motion: the magnetic pull is off (and CSS drops the tilt and lift).
 */
const ITEM = ".magnetic, .lift-3d";
const SCENE = ".parallax";
const PULL = 0.12; // share of the pointer's offset from centre
const MAX_PULL = 4; // px

let current: HTMLElement | null = null;
let scene: HTMLElement | null = null;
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

/** Writes the pointer position into `el`; returns its box and the pointer's offset inside it. */
function track(el: HTMLElement, e: PointerEvent) {
  const r = el.getBoundingClientRect();
  const x = e.clientX - r.left;
  const y = e.clientY - r.top;
  el.style.setProperty("--mx", `${x}px`);
  el.style.setProperty("--my", `${y}px`);
  el.style.setProperty("--lit", "1");
  // -0.5..0.5 across the element: tilt on .lift-3d cards, depth on .parallax scenes
  el.style.setProperty("--px", (x / r.width - 0.5).toFixed(3));
  el.style.setProperty("--py", (y / r.height - 0.5).toFixed(3));
  return { r, x, y };
}

function paint() {
  frame = 0;
  const e = last;
  if (!e) return;
  const t = e.target instanceof Element ? e.target : null;

  // The scene (parallax) and the item under the pointer (lift, magnetic) are tracked separately,
  // so hovering a card inside a scene doesn't reset the scene's depth.
  const nextScene = (t?.closest(SCENE) as HTMLElement | null) ?? null;
  if (scene && scene !== nextScene) release(scene);
  scene = nextScene;
  if (scene && !reduced?.matches) track(scene, e);

  const target = (t?.closest(ITEM) as HTMLElement | null) ?? null;
  if (current && current !== target) release(current);
  current = target;
  if (!target) return;
  const { r, x, y } = track(target, e);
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
  // Touch has no hover: hold the state briefly after the finger lifts, then let it settle.
  if (!el) return;
  setTimeout(() => {
    if (current !== el) return; // another press already took over
    release(el);
    current = null;
  }, 260);
}

function onLeave() {
  if (current) release(current);
  if (scene) release(scene);
  current = null;
  scene = null;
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
