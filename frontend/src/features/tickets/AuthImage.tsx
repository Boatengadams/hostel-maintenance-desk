import { useEffect, useState } from "react";
import { getAccessToken } from "../../lib/api";
import { Skeleton } from "../../ui";

/** Ticket photos need the bearer token, so they are fetched and shown from a blob URL. */
export function AuthImage({ src, alt, className }: { src: string; alt: string; className?: string }) {
  const [url, setUrl] = useState<string | null>(null);
  const [failed, setFailed] = useState(false);
  useEffect(() => {
    let revoked: string | null = null;
    let cancelled = false;
    fetch(src, { headers: { Authorization: `Bearer ${getAccessToken() ?? ""}` } })
      .then((r) => (r.ok ? r.blob() : Promise.reject(new Error(String(r.status)))))
      .then((b) => {
        if (cancelled) return;
        revoked = URL.createObjectURL(b);
        setUrl(revoked);
      })
      .catch(() => !cancelled && setFailed(true));
    return () => {
      cancelled = true;
      if (revoked) URL.revokeObjectURL(revoked);
    };
  }, [src]);
  if (failed) return <div className={`grid place-items-center bg-surface-2 text-xs text-ink-subtle ${className ?? ""}`}>Photo unavailable</div>;
  if (!url) return <Skeleton className={className} />;
  return <img src={url} alt={alt} className={className} />;
}
