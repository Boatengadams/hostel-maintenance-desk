import { Outlet } from "react-router";
import { Icon } from "../ui";

/** Sign-in screens: green brand band on top (phones) or left (laptops), form in a clean white column. */
export function AuthLayout() {
  return (
    <div className="min-h-dvh lg:grid lg:grid-cols-2">
      <div className="flex flex-col justify-between bg-accent px-6 py-8 text-on-accent lg:px-12 lg:py-12">
        <div className="flex items-center gap-2 font-bold">
          <span className="grid size-9 place-items-center rounded-xl bg-on-accent text-accent">
            <Icon name="tool" className="size-5" />
          </span>
          Hostel Maintenance Desk
        </div>
        <div className="mt-8 hidden lg:block">
          <p className="max-w-md text-4xl font-bold leading-tight tracking-tight">Report a fault in two minutes. Know who is coming, and when.</p>
          <p className="mt-4 max-w-md text-on-accent/85">For KNUST hostel residents, hall managers and artisans.</p>
        </div>
        <p className="mt-6 hidden text-xs text-on-accent/75 lg:block">Built by BAGSGRAPHICS TECHNOLOGIES</p>
      </div>
      <div className="flex justify-center px-4 py-10 sm:px-6 lg:items-center">
        <div className="w-full max-w-sm">
          <Outlet />
        </div>
      </div>
    </div>
  );
}
