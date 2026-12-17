import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { api, errorMessage, type Page } from "../../lib/api";
import { Badge, Card, EmptyState, ErrorState, PageHeader, Pagination, SkeletonRows, Table, Td, THead, Th, Tr } from "../../ui";
import { dateTime } from "./types";

interface AiStatus {
  claudeConfigured: boolean;
  model: string;
}

interface Suggestion {
  id: string;
  createdAt: string;
  task: string;
  provider: string;
  model: string | null;
  fallback: boolean;
  output: string | null;
  latencyMs: number;
  error: string | null;
}

export function AiPage() {
  const [page, setPage] = useState(0);
  const status = useQuery({ queryKey: ["admin", "ai", "status"], queryFn: () => api<AiStatus>("/api/admin/ai/status") });
  const log = useQuery({
    queryKey: ["admin", "ai", "log", page],
    queryFn: () => api<Page<Suggestion>>("/api/admin/ai/suggestions", { query: { page, size: 50 } }),
  });

  return (
    <>
      <PageHeader title="AI activity" description="AI only suggests. A person always makes the final decision." />
      <Card title="Status" className="mb-6">
        {status.isPending ? (
          <SkeletonRows rows={1} />
        ) : status.isError ? (
          <ErrorState message={errorMessage(status.error)} />
        ) : status.data.claudeConfigured ? (
          <p className="text-sm">
            <Badge tone="success">Claude connected</Badge> <span className="ml-2 text-ink-muted">Model: {status.data.model}</span>
          </p>
        ) : (
          <p className="text-sm">
            <Badge tone="warning">Rules only</Badge>{" "}
            <span className="ml-2 text-ink-muted">No API key is set, so the built-in rules answer every request.</span>
          </p>
        )}
      </Card>
      {log.isPending ? (
        <SkeletonRows />
      ) : log.isError ? (
        <ErrorState message={errorMessage(log.error)} onRetry={() => log.refetch()} />
      ) : log.data.items.length === 0 ? (
        <EmptyState title="No AI requests yet" />
      ) : (
        <>
          <Table caption="AI requests">
            <THead>
              <Tr>
                <Th>When</Th>
                <Th>Task</Th>
                <Th>Answered by</Th>
                <Th>Result</Th>
                <Th>Time</Th>
              </Tr>
            </THead>
            <tbody>
              {log.data.items.map((s) => (
                <Tr key={s.id}>
                  <Td className="whitespace-nowrap text-ink-muted">{dateTime.format(new Date(s.createdAt))}</Td>
                  <Td>{s.task}</Td>
                  <Td>{s.fallback ? <Badge tone="warning">Rules</Badge> : <Badge tone="success">{s.model ?? "Claude"}</Badge>}</Td>
                  <Td className="max-w-xs truncate text-ink-muted" title={s.error ?? s.output ?? undefined}>
                    {s.output ?? "–"}
                  </Td>
                  <Td className="text-ink-muted">{s.latencyMs} ms</Td>
                </Tr>
              ))}
            </tbody>
          </Table>
          <Pagination page={page} totalPages={log.data.totalPages} onPage={setPage} />
        </>
      )}
    </>
  );
}
