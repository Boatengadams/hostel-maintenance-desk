import { useEffect, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, errorMessage } from "../../lib/api";
import { formatWhen, type SimilarTicket } from "../../lib/hmd";
import { Button, Icon, useToast } from "../../ui";

/**
 * "Same fault nearby?": as the student describes the fault, an open report in their block from the last week that
 * looks like the same problem (same trade, shared words) is offered. "Me too" joins it instead of a duplicate.
 * Only the other report's trade is shown, never its words.
 */
export function SimilarWarning({ text, onJoined }: { text: string; onJoined: (t: SimilarTicket) => void }) {
  const qc = useQueryClient();
  const toast = useToast();
  const [settled, setSettled] = useState("");
  useEffect(() => {
    const t = setTimeout(() => setSettled(text.trim()), 700);
    return () => clearTimeout(t);
  }, [text]);
  const similar = useQuery({
    queryKey: ["similar", settled],
    enabled: settled.length >= 10,
    staleTime: 30_000,
    queryFn: () => api<SimilarTicket[]>(`/api/tickets/similar?text=${encodeURIComponent(settled)}`),
  });
  const join = useMutation({
    mutationFn: (id: string) => api<SimilarTicket>(`/api/tickets/${id}/me-too`, { method: "POST" }),
    onSuccess: (t) => {
      void qc.invalidateQueries({ queryKey: ["similar"] });
      onJoined(t);
    },
    onError: (e) => toast.error(errorMessage(e)),
  });
  const t = similar.data?.find((s) => !s.mine);
  if (!t) return null;
  return (
    <div role="note" className="rounded-control border border-warning/30 bg-warning-soft p-4 text-sm text-warning">
      <p className="flex items-start gap-2 font-semibold">
        <Icon name="people" className="mt-0.5 size-4 shrink-0" />
        {t.fault} reported in Block {t.block} {formatWhen(t.createdAt)}
      </p>
      <p className="mt-1 text-ink-muted">
        {t.number}
        {t.meToo > 0 ? ` · ${t.meToo} ${t.meToo === 1 ? "other student has" : "other students have"} it too` : ""}. Is it the same problem (for
        example the whole block has no water)? Join it instead of sending a new report.
      </p>
      <Button size="sm" variant="secondary" className="mt-3" loading={join.isPending} onClick={() => join.mutate(t.id)}>
        Me too, it's the same
      </Button>
    </div>
  );
}
