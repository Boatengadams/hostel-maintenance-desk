/**
 * The navy band's bottom edge: deep on the left, sweeping up to the right (the restyle's signature shape).
 * Decorative only. Colour comes from `text-*` (fill = currentColor); stretched to the full width.
 */
export function Wave({ className }: { className?: string }) {
  return (
    <svg viewBox="0 0 400 56" preserveAspectRatio="none" className={className} aria-hidden="true" focusable="false">
      <path fill="currentColor" d="M0 0H400V8C330 8 312 50 220 50H0Z" />
    </svg>
  );
}
