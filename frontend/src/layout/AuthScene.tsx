import { useId } from "react";

/**
 * Sign-in illustration (original, drawn here, ~5 KB): a modern hostel block at dusk.
 * The windows switch on one after another, and one flickers before it steadies (a fault, fixed).
 * Layers carry depth classes (.depth-1 … .depth-3) that drift against the pointer inside a .parallax parent.
 * Decorative only.
 */
const FLOORS = [
  { y: 438, h: 62, from: 640, to: 1290 },
  { y: 606, h: 78, from: 530, to: 1310 },
  { y: 714, h: 78, from: 490, to: 1310 },
];
const STEP = 74;
const DARK = new Set([3, 11, 17, 22, 26]); // rooms with nobody in

export function AuthScene({ className }: { className?: string }) {
  const id = useId();
  const u = (n: string) => `url(#${id}-${n})`;
  let n = 0;
  return (
    <svg viewBox="0 0 1600 1000" preserveAspectRatio="xMidYMid slice" className={className} aria-hidden="true" focusable="false">
      <defs>
        <linearGradient id={`${id}-sky`} x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stopColor="#4d5c9e" />
          <stop offset="0.45" stopColor="#8e93c9" />
          <stop offset="0.72" stopColor="#d9b8c9" />
          <stop offset="0.86" stopColor="#f6c9b0" />
        </linearGradient>
        <radialGradient id={`${id}-sun`} cx="0.5" cy="0.5" r="0.5">
          <stop offset="0" stopColor="#ffe3c4" stopOpacity="0.95" />
          <stop offset="1" stopColor="#ffe3c4" stopOpacity="0" />
        </radialGradient>
        <linearGradient id={`${id}-wall`} x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stopColor="#f4f5fc" />
          <stop offset="1" stopColor="#bfc4e6" />
        </linearGradient>
        <linearGradient id={`${id}-glass`} x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stopColor="#2b315f" />
          <stop offset="1" stopColor="#1b1f45" />
        </linearGradient>
        <linearGradient id={`${id}-lit`} x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stopColor="#ffe2b3" />
          <stop offset="1" stopColor="#ff9f6e" />
        </linearGradient>
        <linearGradient id={`${id}-ground`} x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stopColor="#dfe1f3" />
          <stop offset="1" stopColor="#9fa5cf" />
        </linearGradient>
        {/* soft edges from gradients, not blur filters: much cheaper to draw on slow phones */}
        <radialGradient id={`${id}-cloud`} cx="0.5" cy="0.5" r="0.5">
          <stop offset="0" stopColor="#fff" stopOpacity="1" />
          <stop offset="1" stopColor="#fff" stopOpacity="0" />
        </radialGradient>
        <radialGradient id={`${id}-spill`} cx="0.5" cy="0.5" r="0.5">
          <stop offset="0" stopColor="#ffb98a" stopOpacity="1" />
          <stop offset="1" stopColor="#ffb98a" stopOpacity="0" />
        </radialGradient>
      </defs>

      <rect width="1600" height="1000" fill={u("sky")} />
      <g className="depth-1">
        <circle cx="1180" cy="650" r="260" fill={u("sun")} />
        <g fill={u("cloud")}>
          <ellipse cx="260" cy="220" rx="260" ry="46" opacity="0.5" />
          <ellipse cx="760" cy="150" rx="320" ry="40" opacity="0.35" />
          <ellipse cx="1320" cy="250" rx="300" ry="52" opacity="0.45" />
          <ellipse cx="520" cy="360" rx="220" ry="30" opacity="0.3" />
        </g>
        <path d="M0 700 C180 610 330 640 470 600 S760 560 900 620 1200 600 1600 560 V1000 H0Z" fill="#7a80b6" opacity="0.55" />
      </g>
      <g className="depth-2">
        <path d="M0 760 C220 700 420 730 600 700 S980 690 1600 680 V1000 H0Z" fill="#5c6399" opacity="0.6" />
      </g>

      <g className="depth-3">
        {/* ground */}
        <path d="M0 850 C300 820 700 838 1000 832 S1400 820 1600 826 V1000 H0Z" fill={u("ground")} />
        {/* hostel block: curved swoop on the left, three floors of glass */}
        <rect x="430" y="560" width="960" height="290" rx="140" fill={u("wall")} />
        <rect x="590" y="395" width="800" height="175" rx="88" fill={u("wall")} />
        <path d="M410 575 C430 470 530 392 670 386 L1330 386" fill="none" stroke="#fff" strokeWidth="16" strokeLinecap="round" opacity="0.9" />
        {FLOORS.map((f) => (
          <rect key={f.y} x={f.from - 24} y={f.y - 10} width={f.to - f.from + 48} height={f.h + 20} rx={(f.h + 20) / 2} fill={u("glass")} />
        ))}
        {/* warm spill of light on the ground */}
        <ellipse cx="900" cy="872" rx="420" ry="26" fill={u("spill")} opacity="0.6" />
        {FLOORS.map((f) =>
          Array.from({ length: Math.floor((f.to - f.from) / STEP) }, (_, i) => {
            const x = f.from + i * STEP;
            const k = n++;
            const flicker = k === 9; // one window has a fault…
            return (
              <rect
                key={`${f.y}-${i}`}
                x={x}
                y={f.y}
                width={STEP - 14}
                height={f.h}
                rx="10"
                fill={u("lit")}
                className={flicker ? "win win-fix" : DARK.has(k) ? "win-off" : "win"}
                style={{ ["--d" as string]: `${600 + ((k * 7) % 13) * 110}ms` }}
              />
            );
          }),
        )}
        {/* shrubs */}
        <g fill="#363c6d">
          <ellipse cx="400" cy="852" rx="70" ry="30" />
          <ellipse cx="350" cy="860" rx="46" ry="20" />
          <ellipse cx="1430" cy="858" rx="60" ry="24" />
          <path d="M260 860 C260 800 245 760 220 735 M260 860 C268 805 290 772 320 752" stroke="#363c6d" strokeWidth="8" fill="none" strokeLinecap="round" />
        </g>
      </g>
    </svg>
  );
}
