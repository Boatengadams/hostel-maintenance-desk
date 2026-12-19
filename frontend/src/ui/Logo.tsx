import { useId } from "react";

/**
 * The Hostel Maintenance Desk monogram: an H and an M that share their middle stem, with the H's crossbar landing
 * at the same height as the M's centre point, so one line runs through both letters. Drawn on a glossy coral tile.
 * Brand artwork (not an icon), so it is drawn here. `tile={false}` gives the bare letters in currentColor.
 */
export function HmMark({ className = "size-9", tile = true, title }: { className?: string; tile?: boolean; title?: string }) {
  const id = useId();
  return (
    <svg viewBox="0 0 40 40" className={className} role={title ? "img" : undefined} aria-hidden={title ? undefined : true} focusable="false">
      {title && <title>{title}</title>}
      {tile && (
        <>
          <defs>
            <linearGradient id={`${id}-tile`} x1="0" y1="0" x2="0" y2="1">
              <stop offset="0" stopColor="#e0526a" />
              <stop offset="1" stopColor="#b52c45" />
            </linearGradient>
            <linearGradient id={`${id}-gloss`} x1="0" y1="0" x2="0" y2="1">
              <stop offset="0" stopColor="#fff" stopOpacity="0.45" />
              <stop offset="0.55" stopColor="#fff" stopOpacity="0" />
            </linearGradient>
          </defs>
          <rect width="40" height="40" rx="12" fill={`url(#${id}-tile)`} />
          <rect x="0.75" y="0.75" width="38.5" height="38.5" rx="11.25" fill={`url(#${id}-gloss)`} stroke="#fff" strokeOpacity="0.35" strokeWidth="1.5" />
        </>
      )}
      <path
        d="M9.5 11v18M9.5 20h8M17.5 29V11l6.25 9L30 11v18"
        fill="none"
        stroke={tile ? "#fff" : "currentColor"}
        strokeWidth="3.4"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
    </svg>
  );
}
