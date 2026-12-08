import { Suspense } from "react";
import { AppShell } from "@/components/layout/AppShell";
import { Skeleton } from "@/components/ui/states";

/** Every page of this group requires a signed-in user. */
export default function AppLayout({ children }: { children: React.ReactNode }) {
  // Suspense: the shell reads the URL (usePathname), only known at request time
  return (
    <Suspense fallback={<div className="content"><Skeleton height={140} count={3} /></div>}>
      <AppShell>{children}</AppShell>
    </Suspense>
  );
}
