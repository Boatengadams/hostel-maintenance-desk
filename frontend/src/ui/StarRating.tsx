import { cn } from "./cn";
import { haptic } from "../lib/haptics";
import { Icon } from "./Icon";

/** 1–5 stars as a radio group (keyboard and screen-reader friendly). */
export function StarRating({ value, onChange, name = "rating" }: { value: number; onChange: (v: number) => void; name?: string }) {
  return (
    <fieldset className="flex justify-center gap-2">
      <legend className="sr-only">Rating from 1 to 5 stars</legend>
      {[1, 2, 3, 4, 5].map((n) => (
        <label key={n} className="cursor-pointer">
          <input type="radio" name={name} value={n} checked={value === n} onChange={() => (haptic("tick"), onChange(n))} className="peer sr-only" />
          <span
            className={cn(
              "block rounded-full transition-[color,transform] duration-300 [transition-timing-function:var(--ease-spring-bounce)] active:scale-90 peer-focus-visible:outline-2 peer-focus-visible:outline-accent",
              n <= value ? "scale-110 text-[#f5b301]" : "text-line-strong",
            )}
          >
            <Icon name="star" weight={n <= value ? "fill" : "regular"} className="size-10" />
          </span>
          <span className="sr-only">
            {n} {n === 1 ? "star" : "stars"}
          </span>
        </label>
      ))}
    </fieldset>
  );
}
