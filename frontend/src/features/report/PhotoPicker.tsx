import { useEffect, useRef, useState } from "react";
import { api, errorMessage } from "../../lib/api";
import { shrinkPhoto } from "../../lib/image";
import { Icon } from "../../ui";

export interface Photo {
  id: string;
  preview: string;
}

export const MAX_PHOTOS = 3;

/** Up to 3 photos, shrunk and re-encoded in the browser (EXIF stripped) before upload. */
export function PhotoPicker({ label, photos, onChange, onError }: { label: string; photos: Photo[]; onChange: (p: Photo[]) => void; onError: (m: string | null) => void }) {
  const [uploading, setUploading] = useState(false);
  // Preview URLs are freed when a photo is removed and when the picker goes away.
  const previews = useRef(new Set<string>());
  useEffect(() => {
    const urls = previews.current;
    return () => urls.forEach((u) => URL.revokeObjectURL(u));
  }, []);

  const add = async (files: FileList | null) => {
    if (!files) return;
    onError(null);
    setUploading(true);
    let next = photos;
    try {
      for (const f of Array.from(files).slice(0, MAX_PHOTOS - photos.length)) {
        const small = await shrinkPhoto(f);
        const fd = new FormData();
        fd.append("file", small);
        const res = await api<{ id: string }>("/api/files", { method: "POST", body: fd });
        const preview = URL.createObjectURL(small);
        previews.current.add(preview);
        next = [...next, { id: res.id, preview }];
        onChange(next);
      }
    } catch (e) {
      onError(errorMessage(e));
    } finally {
      setUploading(false);
    }
  };

  return (
    <div className="flex flex-wrap gap-3">
      {photos.map((p, i) => (
        <div key={p.id} className="relative">
          <img src={p.preview} alt={`${label}, photo ${i + 1}`} className="size-24 rounded-control object-cover" />
          <button
            type="button"
            aria-label={`Remove photo ${i + 1} of ${label}`}
            onClick={() => {
              URL.revokeObjectURL(p.preview);
              previews.current.delete(p.preview);
              onChange(photos.filter((x) => x.id !== p.id));
            }}
            className="absolute -right-2 -top-2 grid size-7 place-items-center rounded-full bg-ink text-surface"
          >
            <Icon name="x" className="size-4" />
          </button>
        </div>
      ))}
      {photos.length < MAX_PHOTOS && (
        <label className="lift press grid size-24 cursor-pointer place-items-center rounded-control border-2 border-dashed border-accent/50 bg-accent-soft text-accent">
          <span className="flex flex-col items-center gap-1 text-xs font-semibold">
            <Icon name="camera" className="size-6" />
            {uploading ? "Adding…" : "Add photo"}
          </span>
          <input
            type="file"
            accept="image/*"
            capture="environment"
            multiple
            className="sr-only"
            aria-label={`Add photos of ${label}`}
            disabled={uploading}
            onChange={(e) => add(e.target.files)}
          />
        </label>
      )}
    </div>
  );
}
