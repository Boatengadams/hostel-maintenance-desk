import { afterEach, describe, expect, it, vi } from "vitest";
import { haptic } from "./lib/haptics";
import { project, releaseVelocity, rubberband } from "./ui/useSheetDrag";

describe("sheet physics", () => {
  it("projects a flick forward like scroll deceleration", () => {
    expect(project(0)).toBe(0);
    expect(project(1000)).toBeCloseTo(499, 0); // 1000 px/s carries ~0.5 screen further
    expect(project(-1000)).toBeCloseTo(-499, 0);
  });

  it("measures release velocity over the last 100 ms only", () => {
    // held still for 2 s, then flicked 120 px in 60 ms
    const samples = [{ t: 0, y: 0 }, { t: 2000, y: 0 }, { t: 2030, y: 60 }, { t: 2060, y: 120 }];
    expect(releaseVelocity(samples, 2060)).toBeCloseTo(2000, -1);
    // finger stopped before lifting: no throw
    expect(releaseVelocity(samples, 2400)).toBe(0);
    expect(releaseVelocity([], 0)).toBe(0);
  });

  it("resists more the further you pull past the edge, and never passes it", () => {
    const small = Math.abs(rubberband(-20, 400));
    const big = Math.abs(rubberband(-400, 400));
    expect(small).toBeLessThan(20);
    expect(big).toBeLessThan(400 * 0.55);
    expect(big / 400).toBeLessThan(small / 20);
  });
});

describe("haptics", () => {
  afterEach(() => vi.unstubAllGlobals());

  it("vibrates with the named pattern, and is silent (except warnings) under reduced motion", () => {
    const vibrate = vi.fn();
    Object.defineProperty(navigator, "vibrate", { value: vibrate, configurable: true });
    const mm = (reduce: boolean) => vi.fn().mockReturnValue({ matches: reduce, addEventListener() {}, removeEventListener() {} });

    window.matchMedia = mm(false) as unknown as typeof window.matchMedia;
    haptic("success");
    expect(vibrate).toHaveBeenLastCalledWith([12, 40, 18]);

    vibrate.mockClear();
    window.matchMedia = mm(true) as unknown as typeof window.matchMedia;
    haptic("tick");
    expect(vibrate).not.toHaveBeenCalled();
    haptic("warning");
    expect(vibrate).toHaveBeenCalledWith([30, 60, 30]);
  });

  it("never throws when the browser has no vibration", () => {
    Object.defineProperty(navigator, "vibrate", { value: () => { throw new Error("blocked"); }, configurable: true });
    expect(() => haptic("press")).not.toThrow();
  });
});
