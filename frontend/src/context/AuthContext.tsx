"use client";

import { createContext, useCallback, useContext, useEffect, useMemo, useState } from "react";
import { accountApi, authApi, profileApi, setUnauthorizedHandler, tokenStore } from "@/lib/api";
import type { AuthResponse, Profile, User } from "@/lib/types";

type Status = "loading" | "authenticated" | "anonymous";
type Session = { user: User; profile: Profile };

interface AuthContextValue {
  user: User | null;
  profile: Profile | null;
  status: Status;
  login: (email: string, password: string) => Promise<Session>;
  register: (email: string, password: string) => Promise<Session>;
  logout: () => void;
  setProfile: (profile: Profile) => void;
}

const AuthContext = createContext<AuthContextValue | null>(null);

// Account and profile behind the current token
const fetchSession = (): Promise<Session> =>
  Promise.all([accountApi.me(), profileApi.get()]).then(([user, profile]) => ({ user, profile }));

/** Keeps the signed-in user and their profile; the JWT is stored in localStorage. */
export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [user, setUser] = useState<User | null>(null);
  const [profile, setProfile] = useState<Profile | null>(null);
  const [status, setStatus] = useState<Status>("loading");

  const logout = useCallback(() => {
    tokenStore.clear();
    setUser(null);
    setProfile(null);
    setStatus("anonymous");
  }, []);

  const applySession = useCallback((session: Session) => {
    setUser(session.user);
    setProfile(session.profile);
    setStatus("authenticated");
    return session;
  }, []);

  // Restore the session behind a stored token, if any
  useEffect(() => {
    setUnauthorizedHandler(logout);
    const restore = tokenStore.get() ? fetchSession() : Promise.reject(new Error("No stored session"));
    restore.then(applySession).catch(logout);
  }, [applySession, logout]);

  const signIn = useCallback(
    (response: AuthResponse) => {
      tokenStore.set(response.token);
      return fetchSession().then(applySession);
    },
    [applySession],
  );

  const value = useMemo<AuthContextValue>(
    () => ({
      user,
      profile,
      status,
      login: (email, password) => authApi.login(email, password).then(signIn),
      register: (email, password) => authApi.register(email, password).then(signIn),
      logout,
      setProfile,
    }),
    [user, profile, status, signIn, logout],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const context = useContext(AuthContext);
  if (!context) throw new Error("useAuth must be used inside AuthProvider");
  return context;
}
