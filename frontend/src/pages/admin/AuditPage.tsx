import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { api, errorMessage, type Page } from "../../lib/api";
import { EmptyState, ErrorState, Field, Input, PageHeader, Pagination, SkeletonRows, Table, Td, THead, Th, Tr } from "../../ui";
import { dateTime } from "./types";

interface AuditRow {
  id: string;
  createdAt: string;
  actorEmail: string | null;
  action: string;
  targetType: string | null;
  targetId: string | null;
  details: string | null;
  ip: string | null;
}

export function AuditPage() {
  const [action, setAction] = useState("");
  const [actor, setActor] = useState("");
  const [page, setPage] = useState(0);
  const rows = useQuery({
    queryKey: ["admin", "audit", action, actor, page],
    queryFn: () => api<Page<AuditRow>>("/api/admin/audit", { query: { action: action.toUpperCase(), actor, page, size: 50 } }),
  });

  return (
    <>
      <PageHeader title="Audit log" description="Every important action, newest first. Entries cannot be edited or deleted." />
      <div className="mb-4 grid max-w-xl gap-3 sm:grid-cols-2">
        <Field label="Action" hint="For example LOGIN or USER_UPDATED">
          {(a) => <Input {...a} value={action} onChange={(e) => (setAction(e.target.value), setPage(0))} />}
        </Field>
        <Field label="Who (email)">
          {(a) => <Input {...a} value={actor} onChange={(e) => (setActor(e.target.value), setPage(0))} />}
        </Field>
      </div>
      {rows.isPending ? (
        <SkeletonRows />
      ) : rows.isError ? (
        <ErrorState message={errorMessage(rows.error)} onRetry={() => rows.refetch()} />
      ) : rows.data.items.length === 0 ? (
        <EmptyState title="No matching entries" />
      ) : (
        <>
          <Table caption="Audit log">
            <THead>
              <Tr>
                <Th>When</Th>
                <Th>Who</Th>
                <Th>Action</Th>
                <Th>Target</Th>
                <Th>Details</Th>
              </Tr>
            </THead>
            <tbody>
              {rows.data.items.map((r) => (
                <Tr key={r.id}>
                  <Td className="whitespace-nowrap text-ink-muted">{dateTime.format(new Date(r.createdAt))}</Td>
                  <Td>{r.actorEmail ?? "System"}</Td>
                  <Td>
                    <code className="font-mono text-xs">{r.action}</code>
                  </Td>
                  <Td className="text-ink-muted">{r.targetType ?? "–"}</Td>
                  <Td className="max-w-xs truncate text-ink-muted" title={r.details ?? undefined}>
                    {r.details ?? "–"}
                  </Td>
                </Tr>
              ))}
            </tbody>
          </Table>
          <Pagination page={page} totalPages={rows.data.totalPages} onPage={setPage} />
        </>
      )}
    </>
  );
}
