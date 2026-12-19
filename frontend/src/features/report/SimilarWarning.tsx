import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, errorMessage } from "../../lib/api";
import { formatWhen, type SimilarTicket } from "../../lib/hmd";
import { Button, Icon, useToast } from "../../ui";

/**
 * "Same fault nearby?": an open report of this fault in the student's block from the last week. "Me too" joins it
 * (no duplicate ticket); the student can still report their own if theirs is different.
 */
export function SimilarWarning({ faultTypeId, onJoined }: { faultTypeId: string; onJoined: (t: SimilarTicket) => void }) {
  const qc = useQueryClient();
  const toast = useToast();
  const similar = useQuery({
    queryKey: ["similar", faultTypeId],
    queryFn: () => api<SimilarTicket[]>(`/api/tickets/similar?faultTypeId=${encodeURIComponent(faultTypeId)}`),
  });
  const join = useMutation({
    mutationFn: (id: string) => api<SimilarTicket>(`/api/tickets/${id}/me-too`, { method: "POST" }),
    onSuccess: (t) => {
      void qc.invalidateQueries({ queryKey: ["similar", faultTypeId] });
      onJoined(t);
    },
    onError: (e) => toast.error(errorMessage(e)),
  });
  const t = similar.data?.[0];
  if (!t) return null;
  return (
    <div role="note" className="rounded-control border border-warning/30 bg-warning-soft p-4 text-sm text-warning">
      <p className="flex items-start gap-2 font-semibold">
        <Icon name="people" className="mt-0.5 size-4 shrink-0" />
        {t.mine ? "You're already on this report" : `Someone in Block ${t.block} reported this ${formatWhen(t.createdAt)}`}
      </p>
      <p className="mt-1 text-ink-muted">
        {t.number}
        {t.meToo > 0 ? ` · ${t.meToo} ${t.meToo === 1 ? "other student has" : "other students have"} it too` : ""}. If it's the same problem
        (for example the whole block has no water), join it instead of sending a new report.
      </p>
      {!t.mine && (
        <Button size="sm" variant="secondary" className="mt-3" loading={join.isPending} onClick={() => join.mutate(t.id)}>
          Me too, it's the same
        </Button>
      )}
    </div>
  );
}
