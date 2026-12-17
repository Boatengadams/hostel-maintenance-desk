import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { BrowserRouter, Route, Routes } from "react-router";
import { AuthProvider } from "./auth/AuthProvider";
import { GuestOnly, RequireAuth, RequirePermission } from "./auth/guards";
import { ApiError } from "./lib/api";
import { AppShell } from "./layout/AppShell";
import { AuthLayout } from "./layout/AuthLayout";
import { AccountPage } from "./pages/AccountPage";
import { HomePage } from "./pages/HomePage";
import { LoginPage } from "./pages/LoginPage";
import { NotificationsPage } from "./pages/NotificationsPage";
import { ForgotPasswordPage, ResetPasswordPage } from "./pages/PasswordPages";
import { NotFoundPage } from "./pages/StatusPages";
import { AiPage } from "./pages/admin/AiPage";
import { AuditPage } from "./pages/admin/AuditPage";
import { RolesPage } from "./pages/admin/RolesPage";
import { UsersPage } from "./pages/admin/UsersPage";
import { ToastProvider } from "./ui";

export function createQueryClient() {
  return new QueryClient({
    defaultOptions: {
      queries: {
        staleTime: 30_000,
        refetchOnWindowFocus: false,
        // Don't retry errors the user can't fix by waiting.
        retry: (count, e) => !(e instanceof ApiError && e.status < 500) && count < 2,
      },
    },
  });
}

export function AppRoutes() {
  return (
    <Routes>
      <Route element={<GuestOnly />}>
        <Route element={<AuthLayout />}>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/forgot-password" element={<ForgotPasswordPage />} />
          <Route path="/reset-password" element={<ResetPasswordPage />} />
        </Route>
      </Route>
      <Route element={<RequireAuth />}>
        <Route element={<AppShell />}>
          <Route index element={<HomePage />} />
          <Route path="account" element={<AccountPage />} />
          <Route path="notifications" element={<NotificationsPage />} />
          <Route path="admin/users" element={<RequirePermission permission="users:read"><UsersPage /></RequirePermission>} />
          <Route path="admin/roles" element={<RequirePermission permission="roles:read"><RolesPage /></RequirePermission>} />
          <Route path="admin/audit" element={<RequirePermission permission="audit:read"><AuditPage /></RequirePermission>} />
          <Route path="admin/ai" element={<RequirePermission permission="ai:read"><AiPage /></RequirePermission>} />
          <Route path="*" element={<NotFoundPage />} />
        </Route>
      </Route>
    </Routes>
  );
}

const queryClient = createQueryClient();

export function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <ToastProvider>
        <AuthProvider>
          <BrowserRouter>
            <AppRoutes />
          </BrowserRouter>
        </AuthProvider>
      </ToastProvider>
    </QueryClientProvider>
  );
}
