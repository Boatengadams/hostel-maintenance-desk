import { useEffect, useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useAuth } from "../../auth/AuthProvider";
import { api, errorMessage, type Page } from "../../lib/api";
import { applyServerErrors } from "../../lib/forms";
import {
  Badge,
  Button,
  Checkbox,
  Dialog,
  EmptyState,
  ErrorState,
  Field,
  Input,
  PageHeader,
  Pagination,
  SkeletonRows,
  Table,
  Td,
  THead,
  Th,
  Tr,
  useToast,
} from "../../ui";
import { dateTime, type AdminUser, type Role } from "./types";

const baseSchema = z.object({
  fullName: z.string().trim().min(1, "Enter a name").max(120),
  roleIds: z.array(z.string()),
  enabled: z.boolean(),
});
const createSchema = baseSchema.extend({
  email: z.string().trim().min(1, "Enter an email").pipe(z.email("Enter a valid email")),
  password: z.string().min(10, "Use at least 10 characters").max(128),
});
type FormValues = z.infer<typeof createSchema>;

function useDebounced<T>(value: T, ms = 300): T {
  const [v, setV] = useState(value);
  useEffect(() => {
    const t = window.setTimeout(() => setV(value), ms);
    return () => window.clearTimeout(t);
  }, [value, ms]);
  return v;
}

export function UsersPage() {
  const { can } = useAuth();
  const [q, setQ] = useState("");
  const [page, setPage] = useState(0);
  const [editing, setEditing] = useState<AdminUser | "new" | null>(null);
  const query = useDebounced(q);

  const users = useQuery({
    queryKey: ["admin", "users", query, page],
    queryFn: () => api<Page<AdminUser>>("/api/admin/users", { query: { q: query, page, size: 20 } }),
  });

  return (
    <>
      <PageHeader
        title="Users"
        description="People who can sign in, and what they are allowed to do."
        actions={can("users:write") && <Button onClick={() => setEditing("new")}>Add user</Button>}
      />
      <div className="mb-4 max-w-sm">
        <Field label="Search by name or email">
          {(a) => (
            <Input
              {...a}
              type="search"
              value={q}
              onChange={(e) => {
                setQ(e.target.value);
                setPage(0);
              }}
            />
          )}
        </Field>
      </div>
      {users.isPending ? (
        <SkeletonRows />
      ) : users.isError ? (
        <ErrorState message={errorMessage(users.error)} onRetry={() => users.refetch()} />
      ) : users.data.items.length === 0 ? (
        <EmptyState title={query ? "No users match your search" : "No users yet"} />
      ) : (
        <>
          <Table caption="Users">
            <THead>
              <Tr>
                <Th>Name</Th>
                <Th>Email</Th>
                <Th>Roles</Th>
                <Th>Status</Th>
                <Th>Last sign-in</Th>
                <Th>
                  <span className="sr-only">Actions</span>
                </Th>
              </Tr>
            </THead>
            <tbody>
              {users.data.items.map((u) => (
                <Tr key={u.id}>
                  <Td className="font-medium">{u.fullName}</Td>
                  <Td className="text-ink-muted">{u.email}</Td>
                  <Td>
                    <div className="flex flex-wrap gap-1">
                      {u.roles.map((r) => (
                        <Badge key={r}>{r}</Badge>
                      ))}
                    </div>
                  </Td>
                  <Td>{u.enabled ? <Badge tone="success">Active</Badge> : <Badge tone="danger">Disabled</Badge>}</Td>
                  <Td className="text-ink-muted">{u.lastLoginAt ? dateTime.format(new Date(u.lastLoginAt)) : "Never"}</Td>
                  <Td className="text-right">
                    {can("users:write") && (
                      <Button variant="ghost" size="sm" onClick={() => setEditing(u)} aria-label={`Edit ${u.fullName}`}>
                        Edit
                      </Button>
                    )}
                  </Td>
                </Tr>
              ))}
            </tbody>
          </Table>
          <Pagination page={page} totalPages={users.data.totalPages} onPage={setPage} />
        </>
      )}
      {editing && <UserDialog user={editing === "new" ? null : editing} onClose={() => setEditing(null)} />}
    </>
  );
}

function UserDialog({ user, onClose }: { user: AdminUser | null; onClose: () => void }) {
  const toast = useToast();
  const qc = useQueryClient();
  const roles = useQuery({ queryKey: ["admin", "roles"], queryFn: () => api<Role[]>("/api/admin/roles") });
  const isNew = user === null;

  const form = useForm<FormValues>({
    // Editing has no email/password fields, so validate with the smaller schema.
    resolver: zodResolver(isNew ? createSchema : baseSchema) as never,
    defaultValues: { fullName: user?.fullName ?? "", email: "", password: "", enabled: user?.enabled ?? true, roleIds: [] },
  });

  // Select the user's current roles once the role list has loaded.
  useEffect(() => {
    if (roles.data && user) {
      form.setValue("roleIds", roles.data.filter((r) => user.roles.includes(r.name)).map((r) => r.id));
    } else if (roles.data && isNew) {
      form.setValue("roleIds", roles.data.filter((r) => r.name === "USER").map((r) => r.id));
    }
  }, [roles.data, user, isNew, form]);

  const save = useMutation({
    mutationFn: (v: FormValues) =>
      isNew
        ? api<AdminUser>("/api/admin/users", { method: "POST", body: { email: v.email, fullName: v.fullName, password: v.password, roleIds: v.roleIds } })
        : api<AdminUser>(`/api/admin/users/${user.id}`, { method: "PUT", body: { fullName: v.fullName, enabled: v.enabled, roleIds: v.roleIds } }),
    onSuccess: (u) => {
      toast.success(isNew ? `${u.fullName} was added.` : "Changes saved.");
      void qc.invalidateQueries({ queryKey: ["admin"] });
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
      title={isNew ? "Add user" : `Edit ${user.fullName}`}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            Cancel
          </Button>
          <Button type="submit" form="user-form" loading={save.isPending}>
            {isNew ? "Add user" : "Save"}
          </Button>
        </>
      }
    >
      <form id="user-form" noValidate onSubmit={form.handleSubmit((v) => save.mutate(v))} className="flex flex-col gap-4">
        <Field label="Full name" error={errors.fullName?.message}>
          {(a) => <Input {...a} {...form.register("fullName")} />}
        </Field>
        {isNew && (
          <>
            <Field label="Email" error={errors.email?.message}>
              {(a) => <Input {...a} type="email" autoComplete="off" {...form.register("email")} />}
            </Field>
            <Field label="First password" hint="At least 10 characters. Share it privately; they can change it later." error={errors.password?.message}>
              {(a) => <Input {...a} type="password" autoComplete="new-password" {...form.register("password")} />}
            </Field>
          </>
        )}
        <fieldset className="flex flex-col gap-2">
          <legend className="mb-1 text-sm font-medium">Roles</legend>
          {roles.isPending && <SkeletonRows rows={2} />}
          {roles.data?.map((r) => (
            <Checkbox key={r.id} label={r.name} description={r.description ?? undefined} value={r.id} {...form.register("roleIds")} />
          ))}
        </fieldset>
        {!isNew && <Checkbox label="Account is active" description="Disabled accounts cannot sign in." {...form.register("enabled")} />}
      </form>
    </Dialog>
  );
}
