import Link from "next/link";
import { ClipboardList, LineChart, Lock, ShieldCheck, UserRound } from "lucide-react";
import { Logo } from "@/components/ui/Logo";
import { Disclaimer } from "@/components/ui/Disclaimer";

const STEPS = [
  { icon: UserRound, title: "Complétez votre profil", text: "Âge, sexe et niveau d’études : renseignés une seule fois, réutilisés à chaque évaluation." },
  { icon: ClipboardList, title: "Saisissez vos mesures", text: "Taille, poids, tour de taille, mode de vie, HbA1c et glycémie à jeun de vos dernières analyses." },
  { icon: LineChart, title: "Suivez votre évolution", text: "Obtenez une estimation et comparez-la à vos résultats précédents au fil du temps." },
];

const PRIVACY = [
  "Utilisées uniquement pour calculer votre estimation.",
  "Jamais vendues ni partagées avec des tiers.",
  "Supprimables à tout moment depuis votre profil.",
];

/** Public home page. */
export default function LandingPage() {
  return (
    <div className="col" style={{ minHeight: "100vh" }}>
      <header className="topbar">
        <div className="wrap row between" style={{ padding: 0 }}>
          <Logo />
          <nav className="row gap-8">
            <a href="#comment" className="btn btn-ghost desktop-only">Comment ça marche</a>
            <Link href="/login" className="btn btn-secondary">Se connecter</Link>
            <Link href="/register" className="btn btn-primary desktop-only">Créer un compte</Link>
          </nav>
        </div>
      </header>

      <main className="col" style={{ gap: 96, padding: "72px 0" }}>
        <section className="wrap grid-2" style={{ alignItems: "center", gap: 48 }}>
          <div className="col gap-24">
            <span className="badge badge-primary" style={{ alignSelf: "flex-start" }}>Pour les adultes au Maroc</span>
            <h1 className="t-display">Estimez votre risque de diabète en quelques minutes.</h1>
            <p className="muted" style={{ fontSize: 18 }}>
              Renseignez vos mesures, vos antécédents et vos dernières analyses. MediCare AI calcule une estimation de
              risque et suit son évolution dans le temps.
            </p>
            <div className="row-wrap">
              <Link href="/register" className="btn btn-primary btn-lg">Commencer gratuitement</Link>
              <Link href="/login" className="btn btn-secondary btn-lg">J’ai déjà un compte</Link>
            </div>
            <p className="row gap-8 t-sm muted">
              <Lock size={16} aria-hidden="true" /> Vos données restent privées. Aucun partage sans votre accord.
            </p>
          </div>
          <div className="hero-art col gap-16" aria-hidden="true">
            <span className="t-label">Comment se présente un résultat</span>
            <div className="row between">
              <span className="t-num">— / 100</span>
              <span className="badge badge-neutral">Score de risque</span>
            </div>
            <div className="grid-3" style={{ gap: 12 }}>
              {["IMC", "HbA1c", "Glycémie"].map((label) => (
                <div key={label} className="card card-pad col gap-4" style={{ padding: 16 }}>
                  <span className="t-xs subtle">{label}</span>
                  <span className="t-h3">—</span>
                </div>
              ))}
            </div>
            <Disclaimer />
          </div>
        </section>

        <section id="comment" className="wrap col gap-24">
          <div className="col gap-8">
            <h2 className="t-h1">Comment ça marche</h2>
            <p className="muted">Trois étapes, sans rendez-vous.</p>
          </div>
          <div className="grid-3">
            {STEPS.map(({ icon: Icon, title, text }, i) => (
              <article key={title} className="card card-pad col gap-12">
                <span className="empty-ico" style={{ width: 48, height: 48 }}><Icon size={22} aria-hidden="true" /></span>
                <span className="t-label">Étape {i + 1}</span>
                <h3 className="t-h3">{title}</h3>
                <p className="muted">{text}</p>
              </article>
            ))}
          </div>
        </section>

        <section className="wrap grid-2">
          <article className="card card-pad col gap-12">
            <h2 className="t-h2 row gap-8"><ShieldCheck size={22} aria-hidden="true" /> Vos données vous appartiennent</h2>
            <ul className="col gap-8 muted" style={{ margin: 0, paddingLeft: 20 }}>
              {PRIVACY.map((line) => <li key={line}>{line}</li>)}
            </ul>
          </article>
          <article className="card card-pad col gap-12">
            <h2 className="t-h2">Une estimation, pas un diagnostic</h2>
            <p className="muted">
              MediCare AI calcule un score de risque à partir des informations que vous saisissez. Seul un médecin peut poser
              un diagnostic. Consultez un professionnel de santé pour toute question.
            </p>
          </article>
        </section>

        <section className="wrap">
          <div className="card card-pad row-wrap between" style={{ padding: 40 }}>
            <div className="col gap-8">
              <h2 className="t-h2">Prêt à faire votre première évaluation ?</h2>
              <p className="muted">Création de compte en moins d’une minute.</p>
            </div>
            <div className="row-wrap">
              <Link href="/register" className="btn btn-primary btn-lg">Créer un compte</Link>
              <Link href="/login" className="btn btn-secondary btn-lg">Se connecter</Link>
            </div>
          </div>
        </section>
      </main>

      <footer className="topbar" style={{ marginTop: "auto", borderTop: "1px solid var(--border)", borderBottom: 0 }}>
        <div className="wrap row between t-sm muted" style={{ padding: 0 }}>
          <span>© 2026 MediCare AI</span>
          <span>Une estimation du risque, pas un diagnostic médical.</span>
        </div>
      </footer>
    </div>
  );
}
