import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { QueryClientProvider } from "@tanstack/react-query";
import { MemoryRouter } from "react-router";
import { describe, expect, it } from "vitest";
import { AppRoutes, createQueryClient } from "./App";
import { AuthProvider } from "./auth/AuthProvider";
import { safeNext } from "./auth/guards";
import { HttpResponse, admin, http, server, session } from "./test/server";
import { ToastProvider } from "./ui";

function renderApp(path: string) {
  return render(
    <QueryClientProvider client={createQueryClient()}>
      <ToastProvider>
        <AuthProvider>
          <MemoryRouter initialEntries={[path]}>
            <AppRoutes />
          </MemoryRouter>
        </AuthProvider>
      </ToastProvider>
    </QueryClientProvider>,
  );
}

describe("sign-in flow", () => {
  it("sends signed-out visitors to the login page", async () => {
    renderApp("/admin/users");
    expect(await screen.findByRole("heading", { name: "Sign in" })).toBeInTheDocument();
  });

  it("shows field errors before calling the server", async () => {
    renderApp("/login");
    await userEvent.click(await screen.findByRole("button", { name: "Sign in" }));
    expect(await screen.findByText("Enter your email")).toBeInTheDocument();
    expect(screen.getByText("Enter your password")).toBeInTheDocument();
    expect(screen.getByLabelText("Email")).toHaveAttribute("aria-invalid", "true");
  });

  it("shows the server's message for wrong credentials", async () => {
    server.use(
      http.post("*/api/auth/login", () =>
        HttpResponse.json({ status: 401, code: "bad_credentials", detail: "Invalid email or password." }, { status: 401 }),
      ),
    );
    renderApp("/login");
    await userEvent.type(await screen.findByLabelText("Email"), "admin@example.test");
    await userEvent.type(screen.getByLabelText("Password"), "wrong-password");
    await userEvent.click(screen.getByRole("button", { name: "Sign in" }));
    expect(await screen.findByRole("alert")).toHaveTextContent("Invalid email or password.");
  });

  it("signs in, returns to the requested page and lists users", async () => {
    server.use(
      http.post("*/api/auth/login", () => HttpResponse.json(session())),
      http.get("*/api/admin/users", () =>
        HttpResponse.json({
          items: [{ id: "u1", email: "kofi@example.test", fullName: "Kofi Boateng", enabled: true, roles: ["USER"], lastLoginAt: null, createdAt: "2026-12-01T10:00:00Z" }],
          page: 0,
          size: 20,
          total: 1,
          totalPages: 1,
        }),
      ),
    );
    renderApp("/admin/users");
    await userEvent.type(await screen.findByLabelText("Email"), "admin@example.test");
    await userEvent.type(screen.getByLabelText("Password"), "Admin-Password-1");
    await userEvent.click(screen.getByRole("button", { name: "Sign in" }));

    expect(await screen.findByRole("heading", { name: "Users" })).toBeInTheDocument();
    const table = await screen.findByRole("table", { name: "Users" });
    expect(within(table).getByText("Kofi Boateng")).toBeInTheDocument();
    expect(within(table).getByText("Never")).toBeInTheDocument();
  });

  it("hides admin pages from users without the permission", async () => {
    server.use(http.post("*/api/auth/refresh", () => HttpResponse.json(session({ ...admin, roles: ["USER"], permissions: [] }))));
    renderApp("/admin/users");
    expect(await screen.findByRole("heading", { name: "No access" })).toBeInTheDocument();
    expect(screen.queryByRole("link", { name: "Users" })).not.toBeInTheDocument();
  });
});

describe("safeNext", () => {
  it("only allows same-app paths", () => {
    expect(safeNext("/admin/users?x=1")).toBe("/admin/users?x=1");
    expect(safeNext("//evil.example")).toBe("/");
    expect(safeNext("https://evil.example")).toBe("/");
    expect(safeNext(null)).toBe("/");
  });
});
