import { Link } from "react-router";

function Status({ code, title, text }: { code: string; title: string; text: string }) {
  return (
    <div className="py-16">
      <p className="font-mono text-sm text-ink-subtle">{code}</p>
      <h1 className="mt-2 text-2xl font-semibold">{title}</h1>
      <p className="mt-2 max-w-prose text-ink-muted">{text}</p>
      <Link to="/" className="mt-6 inline-block text-sm font-medium text-accent underline underline-offset-4">
        Go to the home page
      </Link>
    </div>
  );
}

export function NotFoundPage() {
  return <Status code="404" title="Page not found" text="The page you asked for does not exist or has moved." />;
}

export function ForbiddenPage() {
  return <Status code="403" title="No access" text="Your account does not have permission to open this page. Ask an administrator if you need it." />;
}
