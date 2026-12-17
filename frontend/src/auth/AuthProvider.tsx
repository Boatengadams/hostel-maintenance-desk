import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from "react";
import { useQueryClient } from "@tanstack/react-query";
import * as client from "../lib/api";
import type { Me } from "../lib/api";

type Status = "loading" | "authenticated" | "anonymous";

interface AuthState {
  status: Status;
  /** True right after this tab signed out on purpose (so we don't remember a ?next= page). */
  signedOut: boolean;
  user: Me | null;
  login: (email: string, password: string) => Promise<Me>;
  logout: () => Promise<void>;
  /** Clears the in-memory session without calling the server (e.g. after a password change). */
  clear: () => void;
  setUser: (u: Me) => void;
  can: (permission: string) => boolean;
}

const AuthContext = createContext<AuthState | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [status, setStatus] = useState<Status>("loading");
  const [user, setUserState] = useState<Me | null>(null);
  const [signedOut, setSignedOut] = useState(false);
  const queryClient = useQueryClient();

  useEffect(() => {
    client.subscribeSession((s) => {
      setUserState(s?.user ?? null);
      setStatus(s ? "authenticated" : "anonymous");
    });
    // Restore the session from the refresh cookie on page load.
    void client.refreshSession().then((s) => {
      if (!s) setStatus("anonymous");
    });
  }, []);

  const login = useCallback(async (email: string, password: string) => {
    const s = await client.login(email, password);
    setSignedOut(false);
    setUserState(s.user);
    setStatus("authenticated");
    return s.user;
  }, []);

  const clear = useCallback(() => {
    client.setAccessToken(null);
    setUserState(null);
    setStatus("anonymous");
    queryClient.clear();
  }, [queryClient]);

  const logout = useCallback(async () => {
    await client.logout();
    setSignedOut(true);
    clear();
  }, [clear]);

  const value = useMemo<AuthState>(
    () => ({
      status,
      signedOut,
      user,
      login,
      logout,
      clear,
      setUser: setUserState,
      can: (p) => user?.permissions.includes(p) ?? false,
    }),
    [status, signedOut, user, login, logout, clear],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthState {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error("useAuth must be used inside <AuthProvider>");
  return ctx;
}
