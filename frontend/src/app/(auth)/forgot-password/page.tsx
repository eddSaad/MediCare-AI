import Link from "next/link";
import { ArrowLeft, Info } from "lucide-react";

/** There is no mail server yet, so the page must not promise a message. */
export default function ForgotPasswordPage() {
  return (
    <div className="col gap-24">
      <Link href="/login" className="row gap-8 t-sm"><ArrowLeft size={16} aria-hidden="true" /> Retour à la connexion</Link>
      <h1 className="t-h1">Mot de passe oublié</h1>
      <div className="banner">
        <Info size={20} aria-hidden="true" />
        <span>La réinitialisation par e-mail n’est pas encore disponible. Aucun e-mail ne vous sera envoyé.</span>
      </div>
      <p className="muted">
        Si vous êtes encore connecté sur un autre appareil et que vous connaissez votre mot de passe, vous pouvez le changer dans votre profil.
      </p>
    </div>
  );
}
