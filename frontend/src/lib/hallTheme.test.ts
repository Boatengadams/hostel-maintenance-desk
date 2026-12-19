import { describe, expect, it } from "vitest";
import { contrast, hallTheme, hallThemeCss } from "./hallTheme";

const halls: [string, string, string | null][] = [
  ["University Hall", "#f5c400", "#111111"],
  ["Unity Hall", "#7b1e3a", null],
  ["Queen Elizabeth II Hall", "#1f4fbf", null],
  // Awkward picks an admin could make: pale, neon, white-on-white, identical colours.
  ["pale", "#fdf6c3", null],
  ["neon", "#39ff14", "#ff00ff"],
  ["white", "#ffffff", "#fefefe"],
  ["same", "#808080", "#808080"],
];

describe("hall themes always stay readable (WCAG AA)", () => {
  it.each(halls)("%s", (_, primary, secondary) => {
    const { light, dark } = hallTheme(primary, secondary);
    // White text on the chrome; highlights on the chrome.
    expect(contrast("#ffffff", light["--color-brand"])).toBeGreaterThanOrEqual(7);
    expect(contrast(light["--color-accent-bright"], light["--color-brand"])).toBeGreaterThanOrEqual(4.5);
    // Light mode: button text, links on the page and on cards, coral-soft pills.
    expect(contrast(light["--color-on-accent"], light["--color-accent"])).toBeGreaterThanOrEqual(4.5);
    expect(contrast(light["--color-accent"], "#e1edf9")).toBeGreaterThanOrEqual(4.5);
    expect(contrast(light["--color-accent"], "#e8f1fb")).toBeGreaterThanOrEqual(4.5);
    expect(contrast(light["--color-accent"], light["--color-accent-soft"])).toBeGreaterThanOrEqual(4.5);
    // Dark mode.
    expect(contrast("#ffffff", dark["--color-brand"])).toBeGreaterThanOrEqual(7);
    expect(contrast(dark["--color-on-accent"], dark["--color-accent"])).toBeGreaterThanOrEqual(4.5);
    expect(contrast(dark["--color-accent"], "#0b0e22")).toBeGreaterThanOrEqual(4.5);
    expect(contrast(dark["--color-accent"], "#151a36")).toBeGreaterThanOrEqual(4.5);
    expect(contrast(dark["--color-accent"], dark["--color-accent-soft"])).toBeGreaterThanOrEqual(4.5);
  });

  it("University Hall reads as yellow and black", () => {
    const { light } = hallTheme("#f5c400", "#111111");
    expect(light["--color-brand"]).toBe("#111111");
    expect(light["--color-accent-bright"]).toBe("#f5c400");
    expect(light["--color-accent"]).toBe("#111111");
    expect(light["--color-on-accent"]).toBe("#f5c400");
  });

  it("writes plain CSS variables only", () => {
    const css = hallThemeCss("#7b1e3a");
    expect(css).toMatch(/^:root\{(--[a-z0-9-]+:#[0-9a-f]{6};)+\}@media \(prefers-color-scheme: dark\)\{:root\{(--[a-z0-9-]+:#[0-9a-f]{6};)+\}\}$/);
  });
});
