import { Outlet } from "react-router";
import { appName } from "./nav";

/** Narrow centred column for sign-in screens. */
export function AuthLayout() {
  return (
    <div className="flex min-h-dvh flex-col items-center justify-center px-4 py-10">
      <div className="w-full max-w-sm">
        <p className="mb-8 text-lg font-semibold tracking-tight">{appName}</p>
        <Outlet />
      </div>
      <p className="mt-10 text-xs text-ink-subtle">Built by BAGSGRAPHICS TECHNOLOGIES</p>
    </div>
  );
}
