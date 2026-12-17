import { HttpResponse, http } from "msw";
import { setupServer } from "msw/node";
import type { Me, Session } from "../lib/api";

export const admin: Me = {
  id: "00000000-0000-0000-0000-000000000001",
  email: "admin@example.test",
  fullName: "Ama Admin",
  roles: ["ADMIN"],
  permissions: ["users:read", "users:write", "roles:read", "roles:write", "audit:read", "ai:read"],
};

export function session(user: Me = admin, token = "token-1"): Session {
  return { accessToken: token, expiresIn: 900, user };
}

/** Default: nobody is signed in. Tests add handlers with server.use(...). */
export const server = setupServer(
  http.post("*/api/auth/refresh", () =>
    HttpResponse.json({ status: 401, code: "no_session", detail: "Please sign in." }, { status: 401 }),
  ),
  http.get("*/api/notifications/unread-count", () => HttpResponse.json({ count: 0 })),
);

export { http, HttpResponse };
