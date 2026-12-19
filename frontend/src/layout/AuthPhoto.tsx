/**
 * The KNUST main entrance (the eagle on the KNUST pillar), supplied by BAGS for the sign-in screens.
 * Two sizes so phones download the small one. It eases in from a slight zoom once, then drifts against the pointer
 * (.depth-1 inside a .parallax parent). `focus` picks which part of the photo stays in view when it is cropped.
 * Decorative: the screens make sense without it.
 */
export function AuthPhoto({ className, priority = false, focus = "50% 45%" }: { className?: string; priority?: boolean; focus?: string }) {
  return (
    <div aria-hidden="true" className={className}>
      <div className="depth-1 absolute -inset-6">
        <img
          src="/img/knust-entrance-1366.webp"
          srcSet="/img/knust-entrance-800.webp 800w, /img/knust-entrance-1366.webp 1366w"
          sizes="(min-width: 1024px) 80vw, 100vw"
          alt=""
          width={1366}
          height={768}
          decoding="async"
          fetchPriority={priority ? "high" : "auto"}
          style={{ objectPosition: focus }}
          className="photo-settle size-full object-cover"
        />
      </div>
    </div>
  );
}
