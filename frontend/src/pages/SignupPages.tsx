import { useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { Link, useSearchParams } from "react-router";
import { api, errorMessage } from "../lib/api";
import { applyServerErrors } from "../lib/forms";
import { Button, Field, Input } from "../ui";

const NAME = /^\p{L}[\p{L} .'-]*$/u;
const nameField = z.string().trim().min(1, "Enter your full name").max(120).regex(NAME, "Use letters, spaces and . ' - only");

const signupSchema = z.object({
  email: z
    .string()
    .trim()
    .min(1, "Enter your university email")
    .pipe(z.email("Enter a valid email"))
    .refine((v) => v.toLowerCase().endsWith("@st.knust.edu.gh"), "Use your @st.knust.edu.gh email"),
  fullName: nameField,
});

export function SignUpPage() {
  const [sentTo, setSentTo] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const form = useForm<z.infer<typeof signupSchema>>({ resolver: zodResolver(signupSchema) });
  const errors = form.formState.errors;

  const onSubmit = form.handleSubmit(async (v) => {
    setError(null);
    try {
      await api("/api/auth/signup", { method: "POST", body: v });
      setSentTo(v.email);
    } catch (e) {
      if (!applyServerErrors(e, form.setError)) setError(errorMessage(e));
    }
  });

  const resend = async () => {
    if (sentTo) await api("/api/auth/resend-verification", { method: "POST", body: { email: sentTo } }).catch(() => undefined);
  };

  if (sentTo) {
    return (
      <div role="status">
        <h1 className="text-2xl font-bold tracking-tight">Check your student email</h1>
        <p className="mt-2 text-sm text-ink-muted">
          We sent a link to <strong className="text-ink">{sentTo}</strong>. Open it to choose your password. It works once and expires in 24 hours.
        </p>
        <Button variant="secondary" className="mt-6 w-full" onClick={resend}>
          Send the link again
        </Button>
        <Link to="/login" className="mt-4 block text-center text-sm font-semibold text-accent hover:underline">
          Back to sign in
        </Link>
      </div>
    );
  }

  return (
    <div>
      <h1 className="text-2xl font-bold tracking-tight">Create your account</h1>
      <p className="mt-1 text-sm text-ink-muted">For students living in KNUST hostels.</p>
      <form onSubmit={onSubmit} noValidate className="mt-6 flex flex-col gap-4">
        {error && (
          <p role="alert" className="rounded-control bg-danger-soft px-3 py-2 text-sm text-danger">
            {error}
          </p>
        )}
        <Field label="University email" hint="Ends with @st.knust.edu.gh" error={errors.email?.message}>
          {(a) => <Input {...a} type="email" autoComplete="email" inputMode="email" {...form.register("email")} />}
        </Field>
        <Field label="Full name" error={errors.fullName?.message}>
          {(a) => <Input {...a} autoComplete="name" {...form.register("fullName")} />}
        </Field>
        <Button type="submit" size="lg" loading={form.formState.isSubmitting}>
          Send me the link
        </Button>
        <p className="text-center text-sm text-ink-muted">
          Already have an account?{" "}
          <Link to="/login" className="font-semibold text-accent hover:underline">
            Sign in
          </Link>
        </p>
      </form>
    </div>
  );
}

const verifySchema = z
  .object({
    fullName: nameField,
    password: z.string().min(10, "Use at least 10 characters").max(128),
    confirm: z.string(),
  })
  .refine((v) => v.password === v.confirm, { path: ["confirm"], message: "The passwords do not match" });

export function VerifyEmailPage() {
  const [params] = useSearchParams();
  const token = params.get("token") ?? "";
  const [done, setDone] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const form = useForm<z.infer<typeof verifySchema>>({ resolver: zodResolver(verifySchema) });
  const errors = form.formState.errors;

  const onSubmit = form.handleSubmit(async (v) => {
    setError(null);
    try {
      await api("/api/auth/verify-email", { method: "POST", body: { token, fullName: v.fullName, password: v.password } });
      setDone(true);
    } catch (e) {
      if (!applyServerErrors(e, form.setError)) setError(errorMessage(e));
    }
  });

  if (done) {
    return (
      <div role="status">
        <h1 className="text-2xl font-bold tracking-tight">You're all set</h1>
        <p className="mt-2 text-sm text-ink-muted">Your email is confirmed. Sign in with your new password.</p>
        <Link to="/login" className="mt-6 inline-flex h-11 w-full items-center justify-center rounded-full bg-accent font-semibold text-on-accent">
          Sign in
        </Link>
      </div>
    );
  }

  return (
    <div>
      <h1 className="text-2xl font-bold tracking-tight">Confirm your email</h1>
      <p className="mt-1 text-sm text-ink-muted">Choose the name and password for your account.</p>
      {!token ? (
        <p role="alert" className="mt-6 text-sm text-danger">
          This link is incomplete. <Link to="/signup" className="font-semibold underline">Ask for a new one</Link>.
        </p>
      ) : (
        <form onSubmit={onSubmit} noValidate className="mt-6 flex flex-col gap-4">
          {error && (
            <p role="alert" className="rounded-control bg-danger-soft px-3 py-2 text-sm text-danger">
              {error} <Link to="/signup" className="font-semibold underline">Ask for a new link</Link>
            </p>
          )}
          <Field label="Full name" error={errors.fullName?.message}>
            {(a) => <Input {...a} autoComplete="name" {...form.register("fullName")} />}
          </Field>
          <Field label="Password" hint="At least 10 characters." error={errors.password?.message}>
            {(a) => <Input {...a} type="password" autoComplete="new-password" {...form.register("password")} />}
          </Field>
          <Field label="Repeat password" error={errors.confirm?.message}>
            {(a) => <Input {...a} type="password" autoComplete="new-password" {...form.register("confirm")} />}
          </Field>
          <Button type="submit" size="lg" loading={form.formState.isSubmitting}>
            Confirm and save
          </Button>
        </form>
      )}
    </div>
  );
}
