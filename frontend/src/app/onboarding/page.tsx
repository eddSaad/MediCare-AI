"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect } from "react";
import { Logo } from "@/components/ui/Logo";
import { Skeleton } from "@/components/ui/states";
import { ProfileForm } from "@/components/profile/ProfileForm";
import { useAuth } from "@/context/AuthContext";

/** "Complete your profile" right after registration. */
export default function OnboardingPage() {
  const { status } = useAuth();
  const router = useRouter();

  useEffect(() => {
    if (status === "anonymous") router.replace("/login");
  }, [status, router]);

  return (
    <div className="col" style={{ minHeight: "100vh" }}>
      <header className="topbar">
        <Logo href="/dashboard" />
        <Link href="/dashboard" className="btn btn-ghost">Plus tard</Link>
      </header>
      <main className="content" style={{ maxWidth: 840, margin: "0 auto" }}>
        <div className="col gap-8">
          <span className="t-label">Bienvenue</span>
          <h1 className="t-h1">Complétez votre profil</h1>
          <p className="muted">Ces informations préremplissent chaque évaluation. Vous pourrez les modifier à tout moment.</p>
        </div>
        {status === "authenticated" ? (
          <ProfileForm
            submitLabel="Enregistrer et continuer"
            onSaved={() => router.push("/dashboard")}
            secondaryAction={<Link href="/dashboard" className="btn btn-secondary btn-lg">Plus tard</Link>}
          />
        ) : (
          <Skeleton height={200} count={3} />
        )}
      </main>
    </div>
  );
}
