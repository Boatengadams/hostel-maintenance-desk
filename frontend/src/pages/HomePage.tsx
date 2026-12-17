import { useAuth } from "../auth/AuthProvider";
import { Card, PageHeader } from "../ui";

/** Placeholder home. Each system replaces this with its own dashboard. */
export function HomePage() {
  const { user } = useAuth();
  const first = user?.fullName.split(" ")[0] ?? "";
  return (
    <>
      <PageHeader title={`Welcome, ${first}`} description="This is the starting screen. Each system replaces it with its own dashboard." />
      <div className="grid gap-4 md:grid-cols-2">
        <Card title="Your access">
          <p className="text-sm text-ink-muted">Roles: {user?.roles.join(", ") || "none"}</p>
          <p className="mt-1 text-sm text-ink-muted">Permissions: {user?.permissions.length ?? 0}</p>
        </Card>
        <Card title="Getting started">
          <p className="text-sm text-ink-muted">Use the menu to open your notifications or, if you are an administrator, manage users and roles.</p>
        </Card>
      </div>
    </>
  );
}
