/**
 * Turns a hall's own colours (any #rrggbb an admin picks) into the app's theme tokens, for light and dark mode.
 * Every text pair is forced to WCAG AA here, so no hall colour can make the app unreadable:
 *   - chrome (header band, sidebar, tab bar) = the hall's darker colour, darkened until white text is at least 7:1
 *   - highlights on that chrome = the hall's lighter colour, adjusted until at least 4.5:1 on it
 *   - buttons and links = the hall colour that reads as text on the page (University Hall: black, with yellow text)
 * Pure functions, unit-tested in hallTheme.test.ts.
 */
type RGB = [number, number, number];

const hex = (h: string): RGB => [1, 3, 5].map((i) => parseInt(h.slice(i, i + 2), 16)) as RGB;
const toHex = (c: RGB) => "#" + c.map((v) => Math.round(Math.max(0, Math.min(255, v))).toString(16).padStart(2, "0")).join("");

/** Mixes `a` toward `b` by `t` (0 = a, 1 = b). */
export function mix(a: string, b: string, t: number) {
  const [x, y] = [hex(a), hex(b)];
  return toHex([x[0] + (y[0] - x[0]) * t, x[1] + (y[1] - x[1]) * t, x[2] + (y[2] - x[2]) * t]);
}

function luminance(h: string) {
  const lin = (v: number) => {
    const s = v / 255;
    return s <= 0.04045 ? s / 12.92 : ((s + 0.055) / 1.055) ** 2.4;
  };
  const [r, g, b] = hex(h);
  return 0.2126 * lin(r) + 0.7152 * lin(g) + 0.0722 * lin(b);
}

export function contrast(a: string, b: string) {
  const [x, y] = [luminance(a), luminance(b)];
  return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
}

/** Pushes `fg` toward black or white (whichever moves away from `bg`) until it reaches `min` contrast on `bg`. */
export function ensure(fg: string, bg: string, min: number) {
  const target = luminance(bg) > 0.18 ? "#000000" : "#ffffff";
  let out = fg;
  for (let t = 0.05; contrast(out, bg) < min && t <= 1.0001; t += 0.05) out = mix(fg, target, t);
  return out;
}

/** The higher-contrast of the candidates on `bg`, preferring the first one that reaches `min`. */
function pick(bg: string, min: number, ...candidates: (string | null)[]) {
  const list = candidates.filter((c): c is string => !!c);
  const best = [...list].sort((a, b) => contrast(b, bg) - contrast(a, bg))[0] ?? "#ffffff";
  return list.find((c) => contrast(c, bg) >= min) ?? best;
}

const LIGHT = { canvas: "#e1edf9", surface: "#e8f1fb" };
const DARK = { canvas: "#0b0e22", surface: "#151a36" };
const INK = "#111111";

type Var =
  | "--color-brand"
  | "--color-brand-2"
  | "--color-accent-bright"
  | "--hall-1"
  | "--hall-2"
  | "--color-accent"
  | "--color-accent-hover"
  | "--color-accent-soft"
  | "--color-on-accent";
export type ThemeVars = Record<Var, string>;

export function hallTheme(primary: string, secondary?: string | null): { light: ThemeVars; dark: ThemeVars } {
  const c1 = primary.toLowerCase();
  const c2 = secondary?.toLowerCase() || null;
  const [darker, lighter] = c2 ? (luminance(c2) < luminance(c1) ? [c2, c1] : [c1, c2]) : [c1, null];

  // Chrome: the darker hall colour, deep enough for white text (7:1).
  const brand = ensure(darker, "#ffffff", 7);
  const brand2 = mix(brand, "#ffffff", 0.12);
  // Highlights on the chrome: the lighter hall colour if it reads there, else a light tint of the hall colour.
  const bright = ensure(lighter ?? mix(c1, "#ffffff", 0.55), brand, 4.5);

  // Buttons and links (light): a hall colour that reads as text on the page; for a light primary (yellow) with a dark
  // second colour, the dark one, carrying the light one as its text.
  const usable = (c: string) => contrast(c, LIGHT.canvas) >= 4.5 && contrast(c, LIGHT.surface) >= 4.5;
  const accent = usable(c1) ? c1 : c2 && usable(c2) ? c2 : ensure(ensure(c1, LIGHT.canvas, 4.5), LIGHT.surface, 4.5);
  const onAccent = pick(accent, 4.5, lighter && lighter !== accent ? lighter : null, "#ffffff", INK);
  // Tints lean toward cloud blue, never white or cream (BAGS, 19 Dec 2026).
  let soft = mix(c1, LIGHT.canvas, 0.97);
  for (let t = 0.98; contrast(accent, soft) < 4.5 && t <= 1.0001; t += 0.02) soft = mix(c1, LIGHT.canvas, t);
  const hover = luminance(accent) < 0.05 ? mix(accent, "#ffffff", 0.16) : mix(accent, "#000000", 0.14);

  // Dark mode: buttons in the hall's lighter colour (or a lightened primary), dark text on them.
  // 5:1 (not just 4.5) leaves room for its tinted background to stay AA too.
  const dAccent = ensure(ensure(lighter ?? c1, DARK.canvas, 5), DARK.surface, 5);
  const dOn = pick(dAccent, 4.5, INK, "#ffffff");
  let dSoft = mix(dAccent, DARK.surface, 0.8);
  for (let t = 0.82; contrast(dAccent, dSoft) < 4.5 && t <= 1.0001; t += 0.02) dSoft = mix(dAccent, DARK.surface, t);

  const shared = {
    "--color-brand": brand,
    "--color-brand-2": brand2,
    "--color-accent-bright": bright,
    "--hall-1": c1,
    "--hall-2": c2 ?? brand,
  };
  return {
    light: {
      ...shared,
      "--color-accent": accent,
      "--color-accent-hover": hover,
      "--color-accent-soft": soft,
      "--color-on-accent": onAccent,
    },
    dark: {
      ...shared,
      "--color-brand": mix(brand, "#000000", 0.2),
      "--color-accent": dAccent,
      "--color-accent-hover": mix(dAccent, "#ffffff", 0.15),
      "--color-accent-soft": dSoft,
      "--color-on-accent": dOn,
    },
  };
}

/** The CSS that applies a hall theme to the whole page (light, plus the dark-mode block). */
export function hallThemeCss(primary: string, secondary?: string | null) {
  const t = hallTheme(primary, secondary);
  const block = (v: ThemeVars) => Object.entries(v).map(([k, val]) => `${k}:${val};`).join("");
  return `:root{${block(t.light)}}@media (prefers-color-scheme: dark){:root{${block(t.dark)}}}`;
}
