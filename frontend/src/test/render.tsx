import { render } from "@testing-library/react";
import { QueryClientProvider } from "@tanstack/react-query";
import { MemoryRouter } from "react-router";
import { AppRoutes, createQueryClient } from "../App";
import { AuthProvider } from "../auth/AuthProvider";
import { ToastProvider } from "../ui";
import type { Me } from "../lib/api";
import { HttpResponse, http, server, session } from "./server";

/** Renders the whole app at `path`, signed in as `user` (or signed out). */
export function renderApp(path: string, user?: Me) {
  if (user) server.use(http.post("*/api/auth/refresh", () => HttpResponse.json(session(user))));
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
