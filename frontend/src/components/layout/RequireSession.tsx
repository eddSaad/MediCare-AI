"use client";

import { useAuth } from "@/context/AuthContext";
import { Skeleton } from "@/components/ui/states";

/** Page-level guard: shows a placeholder until the session is restored (AppShell redirects anonymous users). */
export function RequireSession({ children }: { children: React.ReactNode }) {
  const { status } = useAuth();
  return status === "authenticated" ? children : <Skeleton height={140} count={3} />;
}
