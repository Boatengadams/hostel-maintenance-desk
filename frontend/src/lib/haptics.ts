/**
 * Haptics through the Vibration API (Android browsers; iOS Safari ignores it, so it's purely additive).
 * Rule of utility: only for meaningful moments, fired on the same frame as the visual change.
 */
export type Haptic = "tick" | "press" | "success" | "warning";

const patterns: Record<Haptic, number | number[]> = {
  tick: 8, // a selection snapped (star, slot)
  press: 14, // a commit by the user (job status)
  success: [12, 40, 18], // something important completed (report sent, visit booked)
  warning: [30, 60, 30], // an error the user must notice
};


export function haptic(kind: Haptic): void {
  try {
    if (typeof navigator !== "undefined" && "vibrate" in navigator) {
      if (window.matchMedia?.("(prefers-reduced-motion: reduce)").matches && kind !== "warning") return;
      navigator.vibrate(patterns[kind]);
    }
  } catch {
    // never let feedback break the action
  }
}
