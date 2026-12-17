import { cn } from "./cn";

/** 1–5 stars as a radio group (keyboard and screen-reader friendly). */
export function StarRating({ value, onChange, name = "rating" }: { value: number; onChange: (v: number) => void; name?: string }) {
  return (
    <fieldset className="flex justify-center gap-2">
      <legend className="sr-only">Rating from 1 to 5 stars</legend>
      {[1, 2, 3, 4, 5].map((n) => (
        <label key={n} className="cursor-pointer">
          <input type="radio" name={name} value={n} checked={value === n} onChange={() => onChange(n)} className="peer sr-only" />
          <svg
            viewBox="0 0 24 24"
            aria-hidden="true"
            className={cn("size-10 transition-colors peer-focus-visible:outline-2 peer-focus-visible:outline-accent", n <= value ? "fill-[#f5b301]" : "fill-line")}
          >
            <path d="M12 2.5l2.9 6.1 6.6.8-4.9 4.6 1.3 6.6L12 17.4l-5.9 3.2 1.3-6.6-4.9-4.6 6.6-.8z" />
          </svg>
          <span className="sr-only">
            {n} {n === 1 ? "star" : "stars"}
          </span>
        </label>
      ))}
    </fieldset>
  );
}
