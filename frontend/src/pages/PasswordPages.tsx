import { useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { Link, useSearchParams } from "react-router";
import { api, errorMessage } from "../lib/api";
import { applyServerErrors } from "../lib/forms";
import { Button, Field, Input } from "../ui";

const forgotSchema = z.object({ email: z.string().trim().min(1, "Enter your email").pipe(z.email("Enter a valid email")) });

export function ForgotPasswordPage() {
  const [sent, setSent] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<z.infer<typeof forgotSchema>>({ resolver: zodResolver(forgotSchema) });

  const onSubmit = handleSubmit(async (v) => {
    setError(null);
    try {
      await api("/api/auth/password/forgot", { method: "POST", body: v });
      setSent(true);
    } catch (e) {
      setError(errorMessage(e));
    }
  });

  if (sent) {
    return (
      <div role="status">
        <h1 className="text-2xl font-semibold tracking-tight">Check your email</h1>
        <p className="mt-2 text-sm text-ink-muted">
          If an account uses that address, we have sent a link to reset the password. The link works once and expires in 30 minutes.
        </p>
        <Link to="/login" className="mt-6 inline-block text-sm font-medium text-accent hover:underline">
          Back to sign in
        </Link>
      </div>
    );
  }

  return (
    <div>
      <h1 className="text-2xl font-semibold tracking-tight">Reset your password</h1>
      <p className="mt-1 text-sm text-ink-muted">Enter your email and we will send you a reset link.</p>
      <form onSubmit={onSubmit} noValidate className="mt-6 flex flex-col gap-4">
        {error && (
          <p role="alert" className="text-sm text-danger">
            {error}
          </p>
        )}
        <Field label="Email" error={errors.email?.message}>
          {(a) => <Input {...a} type="email" autoComplete="email" {...register("email")} />}
        </Field>
        <Button type="submit" loading={isSubmitting} className="w-full">
          Send reset link
        </Button>
        <Link to="/login" className="text-center text-sm text-accent hover:underline">
          Back to sign in
        </Link>
      </form>
    </div>
  );
}

export const newPasswordSchema = z
  .object({
    password: z.string().min(10, "Use at least 10 characters").max(128, "Use at most 128 characters"),
    confirm: z.string(),
  })
  .refine((v) => v.password === v.confirm, { path: ["confirm"], message: "The passwords do not match" });

export function ResetPasswordPage() {
  const [params] = useSearchParams();
  const token = params.get("token") ?? "";
  const [done, setDone] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const {
    register,
    handleSubmit,
    setError: setFieldError,
    formState: { errors, isSubmitting },
  } = useForm<z.infer<typeof newPasswordSchema>>({ resolver: zodResolver(newPasswordSchema) });

  const onSubmit = handleSubmit(async (v) => {
    setError(null);
    try {
      await api("/api/auth/password/reset", { method: "POST", body: { token, password: v.password } });
      setDone(true);
    } catch (e) {
      if (!applyServerErrors(e, setFieldError)) setError(errorMessage(e));
    }
  });

  if (!token) {
    return (
      <div>
        <h1 className="text-2xl font-semibold tracking-tight">Link not valid</h1>
        <p className="mt-2 text-sm text-ink-muted">This reset link is incomplete. Ask for a new one.</p>
        <Link to="/forgot-password" className="mt-6 inline-block text-sm font-medium text-accent hover:underline">
          Ask for a new link
        </Link>
      </div>
    );
  }

  if (done) {
    return (
      <div role="status">
        <h1 className="text-2xl font-semibold tracking-tight">Password changed</h1>
        <p className="mt-2 text-sm text-ink-muted">You can now sign in with your new password.</p>
        <Link to="/login" className="mt-6 inline-block text-sm font-medium text-accent hover:underline">
          Sign in
        </Link>
      </div>
    );
  }

  return (
    <div>
      <h1 className="text-2xl font-semibold tracking-tight">Choose a new password</h1>
      <form onSubmit={onSubmit} noValidate className="mt-6 flex flex-col gap-4">
        {error && (
          <p role="alert" className="text-sm text-danger">
            {error}
          </p>
        )}
        <Field label="New password" hint="At least 10 characters." error={errors.password?.message}>
          {(a) => <Input {...a} type="password" autoComplete="new-password" {...register("password")} />}
        </Field>
        <Field label="Repeat new password" error={errors.confirm?.message}>
          {(a) => <Input {...a} type="password" autoComplete="new-password" {...register("confirm")} />}
        </Field>
        <Button type="submit" loading={isSubmitting} className="w-full">
          Save new password
        </Button>
      </form>
    </div>
  );
}
