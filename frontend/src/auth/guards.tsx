import type { ReactNode } from "react";
import { Navigate, Outlet, useLocation, useSearchParams } from "react-router";
import { Spinner } from "../ui";
import { useAuth } from "./AuthProvider";
import { ForbiddenPage } from "../pages/StatusPages";

/** Sends signed-out visitors to /login and brings them back afterwards. */
export function RequireAuth() {
  const { status, signedOut } = useAuth();
  const location = useLocation();
  if (status === "loading") {
    return (
      <div className="grid min-h-dvh place-items-center">
        <Spinner label="Loading…" />
      </div>
    );
  }
  if (status === "anonymous") {
    if (signedOut) return <Navigate to="/login" replace />;
    const next = location.pathname + location.search;
    return <Navigate to={`/login?next=${encodeURIComponent(next)}`} replace />;
  }
  return <Outlet />;
}

/** UI guard only; the API enforces the same permission on the server. */
export function RequirePermission({ permission, children }: { permission: string; children: ReactNode }) {
  const { can } = useAuth();
  return can(permission) ? <>{children}</> : <ForbiddenPage />;
}

/** Keeps signed-in users away from the login screens. */
export function GuestOnly() {
  const { status } = useAuth();
  const [params] = useSearchParams();
  if (status === "loading") return null;
  if (status === "authenticated") return <Navigate to={safeNext(params.get("next"))} replace />;
  return <Outlet />;
}

/** Only allow same-app relative paths as a redirect target. */
export function safeNext(next: string | null): string {
  return next && next.startsWith("/") && !next.startsWith("//") ? next : "/";
}
