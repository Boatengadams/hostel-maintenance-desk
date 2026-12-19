import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { Link, useNavigate } from "react-router";
import { useAuth } from "../auth/AuthProvider";
import { api, errorMessage, type Me } from "../lib/api";
import { applyServerErrors } from "../lib/forms";
import { Button, Card, Field, Input, PageHeader, useToast } from "../ui";

const profileSchema = z.object({ fullName: z.string().trim().min(1, "Enter your name").max(120) });

const passwordSchema = z
  .object({
    currentPassword: z.string().min(1, "Enter your current password"),
    newPassword: z.string().min(10, "Use at least 10 characters").max(128),
    confirm: z.string(),
  })
  .refine((v) => v.newPassword === v.confirm, { path: ["confirm"], message: "The passwords do not match" });

export function AccountPage() {
  const { user, setUser, clear, can, logout } = useAuth();
  const toast = useToast();
  const navigate = useNavigate();

  const profile = useForm<z.infer<typeof profileSchema>>({
    resolver: zodResolver(profileSchema),
    defaultValues: { fullName: user?.fullName ?? "" },
  });
  const password = useForm<z.infer<typeof passwordSchema>>({ resolver: zodResolver(passwordSchema) });

  const saveProfile = profile.handleSubmit(async (v) => {
    try {
      setUser(await api<Me>("/api/auth/me", { method: "PATCH", body: v }));
      toast.success("Your name was saved.");
    } catch (e) {
      if (!applyServerErrors(e, profile.setError)) toast.error(errorMessage(e));
    }
  });

  const changePassword = password.handleSubmit(async (v) => {
    try {
      await api("/api/auth/me/password", {
        method: "POST",
        body: { currentPassword: v.currentPassword, newPassword: v.newPassword },
      });
      clear();
      navigate("/login", { replace: true });
    } catch (e) {
      if (!applyServerErrors(e, password.setError)) toast.error(errorMessage(e));
    }
  });

  return (
    <>
      <PageHeader title="Profile" description={user?.email} />
      {can("tickets:report") && !can("tickets:manage") && (
        <Link to="/room" className="surface-card lift press mb-6 flex items-center justify-between rounded-card border border-line bg-surface p-4 shadow-card hover:border-accent/50">
          <span>
            <span className="block font-semibold">Your room</span>
            <span className="text-sm text-ink-muted">Moved? Update your hostel, room or phone.</span>
          </span>
          <span aria-hidden="true" className="text-accent">›</span>
        </Link>
      )}
      <div className="grid gap-6 lg:grid-cols-2">
        <Card title="Profile">
          <form onSubmit={saveProfile} noValidate className="flex flex-col gap-4">
            <Field label="Full name" error={profile.formState.errors.fullName?.message}>
              {(a) => <Input {...a} autoComplete="name" {...profile.register("fullName")} />}
            </Field>
            <Button type="submit" loading={profile.formState.isSubmitting} className="self-start">
              Save
            </Button>
          </form>
        </Card>
        <Card title="Change password">
          <form onSubmit={changePassword} noValidate className="flex flex-col gap-4">
            <Field label="Current password" error={password.formState.errors.currentPassword?.message}>
              {(a) => <Input {...a} type="password" autoComplete="current-password" {...password.register("currentPassword")} />}
            </Field>
            <Field label="New password" hint="At least 10 characters." error={password.formState.errors.newPassword?.message}>
              {(a) => <Input {...a} type="password" autoComplete="new-password" {...password.register("newPassword")} />}
            </Field>
            <Field label="Repeat new password" error={password.formState.errors.confirm?.message}>
              {(a) => <Input {...a} type="password" autoComplete="new-password" {...password.register("confirm")} />}
            </Field>
            <p className="text-xs text-ink-subtle">You will be signed out everywhere and asked to sign in again.</p>
            <Button type="submit" loading={password.formState.isSubmitting} className="self-start">
              Change password
            </Button>
          </form>
        </Card>
      </div>
      <Button
        variant="secondary"
        className="mt-6 w-full sm:w-auto lg:hidden"
        onClick={async () => {
          await logout();
          navigate("/login", { replace: true });
        }}
      >
        Sign out
      </Button>
    </>
  );
}
