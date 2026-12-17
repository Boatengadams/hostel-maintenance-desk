import { useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useAuth } from "../../auth/AuthProvider";
import { api, errorMessage } from "../../lib/api";
import { applyServerErrors } from "../../lib/forms";
import { Badge, Button, Card, Checkbox, Dialog, ErrorState, Field, Input, PageHeader, SkeletonRows, useToast } from "../../ui";
import type { Permission, Role } from "./types";

const schema = z.object({
  name: z
    .string()
    .trim()
    .min(1, "Enter a name")
    .max(50)
    .regex(/^[A-Z][A-Z0-9_]*$/, "Use CAPITALS, digits and _ (e.g. CARETAKER)"),
  description: z.string().max(255),
  permissions: z.array(z.string()),
});
type Values = z.infer<typeof schema>;

export function RolesPage() {
  const { can } = useAuth();
  const toast = useToast();
  const qc = useQueryClient();
  const [editing, setEditing] = useState<Role | "new" | null>(null);
  const roles = useQuery({ queryKey: ["admin", "roles"], queryFn: () => api<Role[]>("/api/admin/roles") });

  const remove = useMutation({
    mutationFn: (id: string) => api(`/api/admin/roles/${id}`, { method: "DELETE" }),
    onSuccess: () => {
      toast.success("Role deleted.");
      void qc.invalidateQueries({ queryKey: ["admin", "roles"] });
    },
    onError: (e) => toast.error(errorMessage(e)),
  });

  return (
    <>
      <PageHeader
        title="Roles"
        description="A role is a named set of permissions. Give users roles, not single permissions."
        actions={can("roles:write") && <Button onClick={() => setEditing("new")}>Add role</Button>}
      />
      {roles.isPending ? (
        <SkeletonRows />
      ) : roles.isError ? (
        <ErrorState message={errorMessage(roles.error)} onRetry={() => roles.refetch()} />
      ) : (
        <div className="grid gap-4 md:grid-cols-2">
          {roles.data.map((r) => (
            <Card
              key={r.id}
              title={r.name}
              actions={
                <div className="flex items-center gap-2">
                  {r.system && <Badge>System</Badge>}
                  <Badge tone="accent">
                    {r.userCount} {r.userCount === 1 ? "user" : "users"}
                  </Badge>
                </div>
              }
            >
              {r.description && <p className="text-sm text-ink-muted">{r.description}</p>}
              <div className="mt-3 flex flex-wrap gap-1">
                {r.permissions.length === 0 ? (
                  <span className="text-sm text-ink-subtle">No permissions</span>
                ) : (
                  r.permissions.map((p) => (
                    <code key={p} className="rounded bg-surface-2 px-1.5 py-0.5 font-mono text-xs">
                      {p}
                    </code>
                  ))
                )}
              </div>
              {can("roles:write") && (
                <div className="mt-4 flex gap-2">
                  <Button variant="secondary" size="sm" onClick={() => setEditing(r)}>
                    Edit
                  </Button>
                  {!r.system && (
                    <Button
                      variant="ghost"
                      size="sm"
                      onClick={() => {
                        if (window.confirm(`Delete the role ${r.name}? This cannot be undone.`)) remove.mutate(r.id);
                      }}
                    >
                      Delete
                    </Button>
                  )}
                </div>
              )}
            </Card>
          ))}
        </div>
      )}
      {editing && <RoleDialog role={editing === "new" ? null : editing} onClose={() => setEditing(null)} />}
    </>
  );
}

function RoleDialog({ role, onClose }: { role: Role | null; onClose: () => void }) {
  const toast = useToast();
  const qc = useQueryClient();
  const perms = useQuery({ queryKey: ["admin", "permissions"], queryFn: () => api<Permission[]>("/api/admin/permissions") });
  const form = useForm<Values>({
    resolver: zodResolver(schema),
    defaultValues: { name: role?.name ?? "", description: role?.description ?? "", permissions: role?.permissions ?? [] },
  });

  const save = useMutation({
    mutationFn: (v: Values) =>
      role ? api<Role>(`/api/admin/roles/${role.id}`, { method: "PUT", body: v }) : api<Role>("/api/admin/roles", { method: "POST", body: v }),
    onSuccess: () => {
      toast.success("Role saved.");
      void qc.invalidateQueries({ queryKey: ["admin", "roles"] });
      onClose();
    },
    onError: (e) => {
      if (!applyServerErrors(e, form.setError)) toast.error(errorMessage(e));
    },
  });

  const errors = form.formState.errors;
  return (
    <Dialog
      open
      onClose={onClose}
      title={role ? `Edit ${role.name}` : "Add role"}
      description="Changes reach signed-in users within 15 minutes."
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            Cancel
          </Button>
          <Button type="submit" form="role-form" loading={save.isPending}>
            Save
          </Button>
        </>
      }
    >
      <form id="role-form" noValidate onSubmit={form.handleSubmit((v) => save.mutate(v))} className="flex flex-col gap-4">
        <Field label="Name" error={errors.name?.message}>
          {(a) => <Input {...a} disabled={role?.system} {...form.register("name")} />}
        </Field>
        <Field label="Description" error={errors.description?.message}>
          {(a) => <Input {...a} {...form.register("description")} />}
        </Field>
        <fieldset className="flex flex-col gap-3">
          <legend className="mb-1 text-sm font-medium">Permissions</legend>
          {perms.isPending && <SkeletonRows rows={3} />}
          {perms.data?.map((p) => (
            <Checkbox key={p.code} label={p.code} description={p.description} value={p.code} {...form.register("permissions")} />
          ))}
        </fieldset>
      </form>
    </Dialog>
  );
}
