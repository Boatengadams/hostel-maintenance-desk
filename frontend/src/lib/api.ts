/**
 * API client. The access token lives only in memory (never localStorage).
 * On a 401 it refreshes once using the httpOnly refresh cookie, then retries the request.
 * Concurrent 401s share a single refresh call.
 */

export const CLIENT_HEADER = "X-BG-Client";

export interface Me {
  id: string;
  email: string;
  fullName: string;
  roles: string[];
  permissions: string[];
}

export interface Session {
  accessToken: string;
  expiresIn: number;
  user: Me;
}

export interface Page<T> {
  items: T[];
  page: number;
  size: number;
  total: number;
  totalPages: number;
}

/** RFC 9457 problem body as sent by the API. */
export class ApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly fieldErrors: Record<string, string>;

  constructor(status: number, code: string, message: string, fieldErrors: Record<string, string> = {}) {
    super(message);
    this.name = "ApiError";
    this.status = status;
    this.code = code;
    this.fieldErrors = fieldErrors;
  }
}

let accessToken: string | null = null;
let refreshing: Promise<Session | null> | null = null;
let onSessionChange: (s: Session | null) => void = () => {};

export function getAccessToken(): string | null {
  return accessToken;
}

export function setAccessToken(token: string | null) {
  accessToken = token;
}

/** The auth provider registers here so a background refresh or expiry updates React state. */
export function subscribeSession(fn: (s: Session | null) => void) {
  onSessionChange = fn;
}

async function toApiError(res: Response): Promise<ApiError> {
  let body: { detail?: string; code?: string; errors?: Record<string, string> } = {};
  try {
    body = await res.json();
  } catch {
    // not JSON (e.g. a proxy error page)
  }
  const fallback = res.status >= 500 ? "Something went wrong. Please try again." : "The request could not be completed.";
  return new ApiError(res.status, body.code ?? `http_${res.status}`, body.detail ?? fallback, body.errors ?? {});
}

/** Uses the refresh cookie to get a new access token. Returns null when there is no valid session. */
export function refreshSession(): Promise<Session | null> {
  refreshing ??= (async () => {
    try {
      const res = await fetch("/api/auth/refresh", {
        method: "POST",
        credentials: "include",
        headers: { [CLIENT_HEADER]: "web" },
      });
      if (!res.ok) {
        setAccessToken(null);
        onSessionChange(null);
        return null;
      }
      const session = (await res.json()) as Session;
      setAccessToken(session.accessToken);
      onSessionChange(session);
      return session;
    } catch {
      return null;
    } finally {
      refreshing = null;
    }
  })();
  return refreshing;
}

export interface RequestOptions {
  method?: string;
  body?: unknown;
  query?: Record<string, string | number | undefined | null>;
  signal?: AbortSignal;
}

export async function api<T>(path: string, opts: RequestOptions = {}, retried = false): Promise<T> {
  const url = new URL(path, window.location.origin);
  for (const [k, v] of Object.entries(opts.query ?? {})) {
    if (v !== undefined && v !== null && v !== "") url.searchParams.set(k, String(v));
  }
  const headers: Record<string, string> = { Accept: "application/json" };
  let body: BodyInit | undefined;
  if (opts.body instanceof FormData) {
    body = opts.body;
  } else if (opts.body !== undefined) {
    headers["Content-Type"] = "application/json";
    body = JSON.stringify(opts.body);
  }
  if (accessToken) headers.Authorization = `Bearer ${accessToken}`;

  const res = await fetch(url.pathname + url.search, {
    method: opts.method ?? "GET",
    headers,
    body,
    credentials: "include",
    signal: opts.signal,
  });

  if (res.status === 401 && !retried && !path.startsWith("/api/auth/")) {
    const session = await refreshSession();
    if (session) return api<T>(path, opts, true);
  }
  if (!res.ok) throw await toApiError(res);
  if (res.status === 204 || res.headers.get("Content-Length") === "0") return undefined as T;
  const text = await res.text();
  return (text ? JSON.parse(text) : undefined) as T;
}

export async function login(email: string, password: string): Promise<Session> {
  const session = await api<Session>("/api/auth/login", { method: "POST", body: { email, password } });
  setAccessToken(session.accessToken);
  return session;
}

export async function logout(): Promise<void> {
  try {
    await fetch("/api/auth/logout", { method: "POST", credentials: "include", headers: { [CLIENT_HEADER]: "web" } });
  } finally {
    setAccessToken(null);
  }
}

/** Plain-language message for any thrown value. */
export function errorMessage(e: unknown): string {
  if (e instanceof ApiError) return e.message;
  if (e instanceof TypeError) return "Cannot reach the server. Check your connection and try again.";
  return "Something went wrong. Please try again.";
}
