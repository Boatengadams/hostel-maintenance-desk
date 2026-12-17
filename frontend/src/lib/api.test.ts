import { describe, expect, it } from "vitest";
import { HttpResponse, http, server, session } from "../test/server";
import { ApiError, api, errorMessage, setAccessToken } from "./api";

describe("api client", () => {
  it("sends the bearer token and parses JSON", async () => {
    setAccessToken("abc");
    server.use(
      http.get("*/api/things", ({ request }) =>
        HttpResponse.json({ auth: request.headers.get("Authorization"), q: new URL(request.url).searchParams.get("q") }),
      ),
    );
    await expect(api("/api/things", { query: { q: "x", empty: "" } })).resolves.toEqual({ auth: "Bearer abc", q: "x" });
  });

  it("refreshes once on 401 and retries, sharing one refresh between parallel calls", async () => {
    setAccessToken("expired");
    let refreshCalls = 0;
    server.use(
      http.post("*/api/auth/refresh", ({ request }) => {
        refreshCalls++;
        expect(request.headers.get("X-BG-Client")).toBe("web");
        return HttpResponse.json(session(undefined, "fresh"));
      }),
      http.get("*/api/secret", ({ request }) =>
        request.headers.get("Authorization") === "Bearer fresh"
          ? HttpResponse.json({ ok: true })
          : HttpResponse.json({ code: "unauthenticated" }, { status: 401 }),
      ),
    );
    const [a, b] = await Promise.all([api("/api/secret"), api("/api/secret")]);
    expect(a).toEqual({ ok: true });
    expect(b).toEqual({ ok: true });
    expect(refreshCalls).toBe(1);
  });

  it("turns problem documents into ApiError with field errors", async () => {
    server.use(
      http.post("*/api/form", () =>
        HttpResponse.json(
          { status: 400, code: "validation_failed", detail: "Some fields are not valid.", errors: { email: "must be a well-formed email address" } },
          { status: 400 },
        ),
      ),
    );
    const err = await api("/api/form", { method: "POST", body: {} }).catch((e: unknown) => e);
    expect(err).toBeInstanceOf(ApiError);
    expect((err as ApiError).code).toBe("validation_failed");
    expect((err as ApiError).fieldErrors.email).toMatch(/email/);
    expect(errorMessage(err)).toBe("Some fields are not valid.");
  });

  it("handles 204 and non-JSON server errors", async () => {
    server.use(
      http.delete("*/api/x", () => new HttpResponse(null, { status: 204 })),
      http.get("*/api/broken", () => new HttpResponse("<html>Bad gateway</html>", { status: 502 })),
    );
    await expect(api("/api/x", { method: "DELETE" })).resolves.toBeUndefined();
    const err = await api("/api/broken").catch((e: unknown) => e);
    expect((err as ApiError).status).toBe(502);
    expect(errorMessage(err)).toMatch(/try again/);
    expect(errorMessage(new TypeError("fetch failed"))).toMatch(/Cannot reach the server/);
  });
});
