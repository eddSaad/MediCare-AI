import Link from "next/link";
import { Logo } from "@/components/ui/Logo";

export default function NotFound() {
  return (
    <div className="center-page">
      <div className="col gap-16" style={{ alignItems: "center", textAlign: "center" }}>
        <Logo />
        <span className="t-display" style={{ color: "var(--primary)" }}>404</span>
        <h1 className="t-h1">Page introuvable</h1>
        <p className="muted">Le lien est peut-être incorrect, ou la page a été déplacée.</p>
        <div className="row-wrap" style={{ justifyContent: "center" }}>
          <Link href="/dashboard" className="btn btn-primary">Retour au tableau de bord</Link>
          <Link href="/" className="btn btn-secondary">Page d’accueil</Link>
        </div>
      </div>
    </div>
  );
}
