"use client";

import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useEffect } from "react";
import { FlaskConical, History, Home, LogOut, MessageCircle, Plus, User, Users, Utensils } from "lucide-react";
import { useAuth } from "@/context/AuthContext";
import { Logo } from "@/components/ui/Logo";
import { Disclaimer } from "@/components/ui/Disclaimer";
import { initials } from "@/lib/format";
import { ROLE_LABELS } from "@/lib/labels";

const NAV = [
  { href: "/dashboard", label: "Tableau de bord", short: "Accueil", icon: Home },
  { href: "/assessment", label: "Nouvelle évaluation", short: "Évaluer", icon: Plus },
  { href: "/history", label: "Historique", short: "Historique", icon: History },
  { href: "/lab-tests", label: "Analyses", short: "Analyses", icon: FlaskConical },
  { href: "/nutrition", label: "Nutrition", short: "Nutrition", icon: Utensils },
  { href: "/assistant", label: "Assistant", short: "Assistant", icon: MessageCircle },
  { href: "/profile", label: "Profil", short: "Profil", icon: User },
];

/** Signed-in layout: sidebar (desktop), top bar, bottom nav (mobile). Redirects anonymous visitors; pages guard themselves with RequireSession. */
export function AppShell({ children }: { children: React.ReactNode }) {
  const { user, profile, status, logout } = useAuth();
  const pathname = usePathname();
  const router = useRouter();
  const isAdmin = user?.role === "ADMIN";

  useEffect(() => {
    if (status === "anonymous") router.replace("/login");
  }, [status, router]);

  const isActive = (href: string) => pathname === href || (href !== "/dashboard" && pathname.startsWith(href));
  const name = [profile?.firstName, profile?.lastName].filter(Boolean).join(" ") || user?.email;

  return (
    <div className="shell">
      <aside className="side" aria-label="Navigation principale">
        <Logo href="/dashboard" />
        <nav className="nav">
          {NAV.map(({ href, label, icon: Icon }) => (
            <Link key={href} href={href} className={isActive(href) ? "on" : ""} aria-current={isActive(href) ? "page" : undefined}>
              <Icon size={20} aria-hidden="true" />
              {label}
            </Link>
          ))}
          {isAdmin && (
            <>
              <span className="nav-sep">Administration</span>
              <Link href="/admin" className={isActive("/admin") ? "on" : ""}>
                <Users size={20} aria-hidden="true" />
                Utilisateurs
              </Link>
            </>
          )}
        </nav>
        <div style={{ marginTop: "auto" }}>
          <Disclaimer short />
        </div>
      </aside>

      <div className="main">
        <header className="topbar">
          <span className="mobile-only">
            <Logo href="/dashboard" />
          </span>
          <span className="desktop-only" />
          {user && (
            <div className="row gap-8">
              <Link href="/profile" className="usermenu" aria-label="Mon profil">
                <span className="avatar">{initials(profile?.firstName, profile?.lastName, user.email)}</span>
                <span className="col desktop-only" style={{ lineHeight: 1.2 }}>
                  <span className="t-sm strong">{name}</span>
                  <span className="t-xs subtle">{ROLE_LABELS[user.role]}</span>
                </span>
              </Link>
              <button type="button" className="btn btn-ghost btn-icon" aria-label="Se déconnecter" onClick={logout}>
                <LogOut size={20} />
              </button>
            </div>
          )}
        </header>

        <main className="content">{children}</main>

        <nav className="bottomnav" aria-label="Navigation mobile" style={{ marginTop: "auto" }}>
          {NAV.map(({ href, short, icon: Icon }) => (
            <Link key={href} href={href} className={isActive(href) ? "on" : ""}>
              {href === "/assessment" ? (
                <span className="fab-c"><Icon size={20} aria-hidden="true" /></span>
              ) : (
                <Icon size={20} aria-hidden="true" />
              )}
              {short}
            </Link>
          ))}
        </nav>
      </div>
    </div>
  );
}
