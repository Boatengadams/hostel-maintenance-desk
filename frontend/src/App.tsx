import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { BrowserRouter, Route, Routes } from "react-router";
import { AuthProvider } from "./auth/AuthProvider";
import { GuestOnly, RequireAuth, RequirePermission } from "./auth/guards";
import { ApiError } from "./lib/api";
import { AppShell } from "./layout/AppShell";
import { AuthLayout } from "./layout/AuthLayout";
import { AccountPage } from "./pages/AccountPage";
import { LoginPage } from "./pages/LoginPage";
import { NotificationsPage } from "./pages/NotificationsPage";
import { ForgotPasswordPage, ResetPasswordPage } from "./pages/PasswordPages";
import { SignUpPage, VerifyEmailPage } from "./pages/SignupPages";
import { TicketPage } from "./pages/TicketPage";
import { HomePage } from "./pages/student/HomePage";
import { MyTicketsPage } from "./pages/student/MyTicketsPage";
import { ReportPage } from "./pages/student/ReportPage";
import { RoomPage } from "./pages/student/RoomPage";
import { NotFoundPage } from "./pages/StatusPages";
import { ToastProvider, SkeletonRows } from "./ui";
import { lazy, Suspense } from "react";

// Staff and admin screens load on demand, so students on mobile data download less.
const QueuePage = lazy(() => import("./pages/manage/QueuePage").then((m) => ({ default: m.QueuePage })));
const InsightsPage = lazy(() => import("./pages/manage/InsightsPage").then((m) => ({ default: m.InsightsPage })));
const ArtisansPage = lazy(() => import("./pages/manage/ArtisansPage").then((m) => ({ default: m.ArtisansPage })));
const JobsPage = lazy(() => import("./pages/jobs/JobsPage").then((m) => ({ default: m.JobsPage })));
const CatalogPage = lazy(() => import("./pages/admin/CatalogPage").then((m) => ({ default: m.CatalogPage })));
const UsersPage = lazy(() => import("./pages/admin/UsersPage").then((m) => ({ default: m.UsersPage })));
const RolesPage = lazy(() => import("./pages/admin/RolesPage").then((m) => ({ default: m.RolesPage })));
const AuditPage = lazy(() => import("./pages/admin/AuditPage").then((m) => ({ default: m.AuditPage })));
const AiPage = lazy(() => import("./pages/admin/AiPage").then((m) => ({ default: m.AiPage })));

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
    <Suspense fallback={<SkeletonRows rows={4} />}>
    <Routes>
      {/* The brand panel paints at once; only the form waits for the "already signed in?" check. */}
      <Route element={<AuthLayout />}>
        <Route element={<GuestOnly />}>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/signup" element={<SignUpPage />} />
          <Route path="/forgot-password" element={<ForgotPasswordPage />} />
          <Route path="/reset-password" element={<ResetPasswordPage />} />
        </Route>
      </Route>
      <Route element={<AuthLayout />}>
        <Route path="/verify-email" element={<VerifyEmailPage />} />
      </Route>
      <Route element={<RequireAuth />}>
        <Route element={<AppShell />}>
          <Route index element={<HomePage />} />
          <Route path="account" element={<AccountPage />} />
          <Route path="report" element={<RequirePermission permission="tickets:report"><ReportPage /></RequirePermission>} />
          <Route path="tickets" element={<RequirePermission permission="tickets:report"><MyTicketsPage /></RequirePermission>} />
          <Route path="tickets/:id" element={<TicketPage />} />
          <Route path="room" element={<RequirePermission permission="tickets:report"><RoomPage /></RequirePermission>} />
          <Route path="manage" element={<RequirePermission permission="tickets:manage"><QueuePage /></RequirePermission>} />
          <Route path="manage/insights" element={<RequirePermission permission="insights:read"><InsightsPage /></RequirePermission>} />
          <Route path="manage/artisans" element={<RequirePermission permission="artisans:manage"><ArtisansPage /></RequirePermission>} />
          <Route path="jobs" element={<RequirePermission permission="jobs:work"><JobsPage /></RequirePermission>} />
          <Route path="admin/catalog" element={<RequirePermission permission="catalog:manage"><CatalogPage /></RequirePermission>} />
          <Route path="notifications" element={<NotificationsPage />} />
          <Route path="admin/users" element={<RequirePermission permission="users:read"><UsersPage /></RequirePermission>} />
          <Route path="admin/roles" element={<RequirePermission permission="roles:read"><RolesPage /></RequirePermission>} />
          <Route path="admin/audit" element={<RequirePermission permission="audit:read"><AuditPage /></RequirePermission>} />
          <Route path="admin/ai" element={<RequirePermission permission="ai:read"><AiPage /></RequirePermission>} />
          <Route path="*" element={<NotFoundPage />} />
        </Route>
      </Route>
    </Routes>
    </Suspense>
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
