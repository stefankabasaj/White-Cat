"use client";

import { useQueryClient } from "@tanstack/react-query";
import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from "react";
import { onSessionChange, refreshSession, request, setSession } from "./api";
import { ROLE_ORDER, type AuthResponse, type Me, type Role } from "./types";

type Status = "loading" | "authenticated" | "unauthenticated";

export interface RegisterInput {
  fullName: string;
  email: string;
  password: string;
  organizationName: string;
}

export interface AcceptInvitationInput {
  token: string;
  fullName?: string;
  password: string;
}

interface AuthContextValue {
  status: Status;
  me: Me | null;
  login: (email: string, password: string) => Promise<void>;
  register: (input: RegisterInput) => Promise<void>;
  acceptInvitation: (input: AcceptInvitationInput) => Promise<void>;
  logout: () => Promise<void>;
  switchOrganization: (organizationId: string) => Promise<void>;
  /** replace the cached profile (after renaming the organization or updating the profile) */
  updateMe: (me: Me) => void;
  /** true when the current role is at least `minimum` */
  can: (minimum: Role) => boolean;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient();
  const [state, setState] = useState<{ status: Status; me: Me | null }>({ status: "loading", me: null });

  useEffect(() => {
    const unsubscribe = onSessionChange((session) => {
      if (session) {
        setState({ status: "authenticated", me: session.me });
      } else {
        queryClient.clear();
        setState({ status: "unauthenticated", me: null });
      }
    });
    // restore the session from the HttpOnly refresh cookie on first load
    void refreshSession().then((session) => {
      if (!session) {
        setState((current) => (current.status === "loading" ? { status: "unauthenticated", me: null } : current));
      }
    });
    return unsubscribe;
  }, [queryClient]);

  const login = useCallback(
    async (email: string, password: string) => {
      const session = await request<AuthResponse>("/api/auth/login", {
        method: "POST",
        body: { email, password },
        auth: false,
      });
      queryClient.clear();
      setSession(session);
    },
    [queryClient],
  );

  const register = useCallback(
    async (input: RegisterInput) => {
      const session = await request<AuthResponse>("/api/auth/register", {
        method: "POST",
        body: input,
        auth: false,
      });
      queryClient.clear();
      setSession(session);
    },
    [queryClient],
  );

  const acceptInvitation = useCallback(
    async (input: AcceptInvitationInput) => {
      const session = await request<AuthResponse>("/api/auth/accept-invitation", {
        method: "POST",
        body: input,
        auth: false,
      });
      queryClient.clear();
      setSession(session);
    },
    [queryClient],
  );

  const logout = useCallback(async () => {
    try {
      await request<void>("/api/auth/logout", { method: "POST", body: {}, auth: false });
    } finally {
      setSession(null);
    }
  }, []);

  const switchOrganization = useCallback(
    async (organizationId: string) => {
      const session = await request<AuthResponse>("/api/auth/switch-organization", {
        method: "POST",
        body: { organizationId },
      });
      queryClient.clear();
      setSession(session);
    },
    [queryClient],
  );

  const updateMe = useCallback((me: Me) => {
    setState((current) => (current.status === "authenticated" ? { status: "authenticated", me } : current));
  }, []);

  const value = useMemo<AuthContextValue>(
    () => ({
      status: state.status,
      me: state.me,
      login,
      register,
      acceptInvitation,
      logout,
      switchOrganization,
      updateMe,
      can: (minimum) => {
        if (!state.me) return false;
        return ROLE_ORDER.indexOf(state.me.role) >= ROLE_ORDER.indexOf(minimum);
      },
    }),
    [state, login, register, acceptInvitation, logout, switchOrganization, updateMe],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext);
  if (!context) throw new Error("useAuth must be used inside <AuthProvider>");
  return context;
}

/** For pages inside the authenticated shell, where `me` is guaranteed to exist. */
export function useMe(): Me {
  const { me } = useAuth();
  if (!me) throw new Error("useMe requires an authenticated session");
  return me;
}
