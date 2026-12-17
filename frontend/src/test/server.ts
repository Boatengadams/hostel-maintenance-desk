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
  // Live updates: an empty answer; the client just waits and retries.
  http.get("*/api/live", () => new HttpResponse(null, { status: 204 })),
);

export { http, HttpResponse };

export const student: Me = {
  id: "00000000-0000-0000-0000-0000000000s1",
  email: "ama@st.knust.edu.gh",
  fullName: "Ama Mensah",
  roles: ["RESIDENT"],
  permissions: ["tickets:report"],
};

export const manager: Me = {
  id: "00000000-0000-0000-0000-0000000000m1",
  email: "efua@example.com",
  fullName: "Efua Manager",
  roles: ["MANAGER"],
  permissions: ["tickets:manage", "artisans:manage", "insights:read"],
};

export const artisan: Me = {
  id: "00000000-0000-0000-0000-0000000000a1",
  email: "kojo@example.com",
  fullName: "Kojo Electric",
  roles: ["ARTISAN"],
  permissions: ["jobs:work"],
};
