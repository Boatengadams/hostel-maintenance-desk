import { useState } from "react";
import { Link } from "react-router";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, errorMessage, type Page } from "../lib/api";
import { Badge, Button, EmptyState, ErrorState, PageHeader, Pagination, SkeletonRows, cn, useToast } from "../ui";

interface Notification {
  id: string;
  title: string;
  body: string | null;
  link: string | null;
  read: boolean;
  createdAt: string;
}

const dateFmt = new Intl.DateTimeFormat(undefined, { dateStyle: "medium", timeStyle: "short" });

export function NotificationsPage() {
  const [page, setPage] = useState(0);
  const qc = useQueryClient();
  const toast = useToast();
  const list = useQuery({
    queryKey: ["notifications", page],
    queryFn: () => api<Page<Notification>>("/api/notifications", { query: { page, size: 20 } }),
  });

  const invalidate = () => qc.invalidateQueries({ queryKey: ["notifications"] });
  const markRead = useMutation({
    mutationFn: (id: string) => api(`/api/notifications/${id}/read`, { method: "POST" }),
    onSuccess: invalidate,
    onError: (e) => toast.error(errorMessage(e)),
  });
  const markAll = useMutation({
    mutationFn: () => api("/api/notifications/read-all", { method: "POST" }),
    onSuccess: invalidate,
    onError: (e) => toast.error(errorMessage(e)),
  });

  return (
    <>
      <PageHeader
        title="Notifications"
        actions={
          <Button variant="secondary" size="sm" loading={markAll.isPending} onClick={() => markAll.mutate()}>
            Mark all as read
          </Button>
        }
      />
      {list.isPending ? (
        <SkeletonRows />
      ) : list.isError ? (
        <ErrorState message={errorMessage(list.error)} onRetry={() => list.refetch()} />
      ) : list.data.items.length === 0 ? (
        <EmptyState title="No notifications yet" description="Updates about your work will appear here." />
      ) : (
        <>
          <ul className="surface-card divide-y divide-line rounded-card border border-line bg-surface">
            {list.data.items.map((n) => (
              <li key={n.id} className={cn("flex flex-wrap items-start justify-between gap-3 px-5 py-4", !n.read && "bg-accent-soft/40")}>
                <div className="min-w-0">
                  <p className="flex items-center gap-2 font-medium">
                    {n.title} {!n.read && <Badge tone="accent">New</Badge>}
                  </p>
                  {n.body && <p className="mt-1 text-sm text-ink-muted">{n.body}</p>}
                  <p className="mt-1 text-xs text-ink-subtle">{dateFmt.format(new Date(n.createdAt))}</p>
                </div>
                <div className="flex gap-2">
                  {n.link && (
                    <Link to={n.link} onClick={() => !n.read && markRead.mutate(n.id)} className="text-sm font-medium text-accent hover:underline">
                      Open
                    </Link>
                  )}
                  {!n.read && (
                    <Button variant="ghost" size="sm" onClick={() => markRead.mutate(n.id)}>
                      Mark as read
                    </Button>
                  )}
                </div>
              </li>
            ))}
          </ul>
          <Pagination page={page} totalPages={list.data.totalPages} onPage={setPage} />
        </>
      )}
    </>
  );
}
