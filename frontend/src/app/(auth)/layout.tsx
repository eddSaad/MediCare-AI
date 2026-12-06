import { Logo } from "@/components/ui/Logo";

/** Split layout shared by login, register and forgot password. */
export default function AuthLayout({ children }: { children: React.ReactNode }) {
  return (
    <div className="auth-split">
      <aside className="auth-aside">
        <Logo />
        <div className="col gap-16">
          <h2 className="t-h1">Suivez votre risque de diabète, mesure après mesure.</h2>
          <p style={{ opacity: 0.85 }}>Chaque évaluation enregistre vos mesures. Vous voyez l’évolution, pas seulement un chiffre.</p>
        </div>
        <p className="t-sm" style={{ opacity: 0.85 }}>Une estimation du risque, pas un diagnostic médical.</p>
      </aside>
      <main className="auth-main">
        <div className="auth-card col gap-24">
          <span className="mobile-only"><Logo /></span>
          {children}
        </div>
      </main>
    </div>
  );
}
