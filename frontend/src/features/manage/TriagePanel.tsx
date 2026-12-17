import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, errorMessage } from "../../lib/api";
import { priorityLabel, type Category, type Priority, type TicketDetail, type Triage } from "../../lib/hmd";
import { Badge, Button, Card, Field, Select, useToast } from "../../ui";

/**
 * FR8: the manager confirms or corrects the suggestion. The AI's part is labelled as AI (NFR7).
 * Render with key={categoryId-priority} so the form resets when a new suggestion arrives.
 */
export function TriagePanel({ ticket, triage }: { ticket: TicketDetail; triage: Triage | null }) {
  const qc = useQueryClient();
  const toast = useToast();
  const cats = useQuery({ queryKey: ["categories"], queryFn: () => api<Category[]>("/api/categories") });
  const [categoryId, setCategoryId] = useState(ticket.categoryId ?? "");
  const [priority, setPriority] = useState<Priority | "">(ticket.priority ?? "");

  const save = useMutation({
    mutationFn: () => api<Triage>(`/api/manage/tickets/${ticket.id}/triage`, { method: "PUT", body: { categoryId, priority } }),
    onSuccess: () => {
      toast.success("Category and priority confirmed.");
      void qc.invalidateQueries({ queryKey: ["ticket", ticket.id] });
      void qc.invalidateQueries({ queryKey: ["queue"] });
    },
    onError: (e) => toast.error(errorMessage(e)),
  });

  const sourceLabel = triage?.source === "AI" ? "AI suggestion" : triage?.source === "KEYWORDS" ? "Sorted by keywords" : "Set by a manager";
  const closed = ["CLOSED", "CANCELLED"].includes(ticket.status);
  return (
    <Card title="Sort the fault" actions={ticket.triageConfirmed ? <Badge tone="success">Confirmed</Badge> : <Badge tone="warning">Needs your check</Badge>}>
      {triage ? (
        <div className="mb-4 rounded-control bg-surface-2 p-3 text-sm">
          <p className="font-semibold">
            {sourceLabel}: {triage.suggestedCategory} · {priorityLabel[triage.suggestedPriority]}
            {triage.source === "AI" && <span className="font-normal text-ink-subtle"> ({Math.round(triage.confidence * 100)}% sure)</span>}
          </p>
          {triage.reason && <p className="mt-1 text-ink-muted">{triage.reason}</p>}
          {triage.tools && <p className="mt-1 text-ink-muted">Tools: {triage.tools}</p>}
        </div>
      ) : (
        <p className="mb-4 text-sm text-ink-muted">The suggestion is still being prepared. You can decide now.</p>
      )}
      <div className="grid gap-3 sm:grid-cols-2">
        <Field label="Category">
          {(a) => (
            <Select {...a} value={categoryId} disabled={closed} onChange={(e) => setCategoryId(e.target.value)}>
              <option value="">Choose…</option>
              {cats.data?.map((c) => (
                <option key={c.id} value={c.id}>
                  {c.name}
                </option>
              ))}
            </Select>
          )}
        </Field>
        <Field label="Priority">
          {(a) => (
            <Select {...a} value={priority} disabled={closed} onChange={(e) => setPriority(e.target.value as Priority)}>
              <option value="">Choose…</option>
              {(["EMERGENCY", "HIGH", "MEDIUM", "LOW"] as Priority[]).map((p) => (
                <option key={p} value={p}>
                  {priorityLabel[p]}
                </option>
              ))}
            </Select>
          )}
        </Field>
      </div>
      {!closed && (
        <Button className="mt-4" disabled={!categoryId || !priority} loading={save.isPending} onClick={() => save.mutate()}>
          {ticket.triageConfirmed ? "Save changes" : "Confirm"}
        </Button>
      )}
    </Card>
  );
}
