"use client";

import Link from "next/link";
import { useState } from "react";
import { ArrowLeft, CheckCircle2 } from "lucide-react";
import { Field } from "@/components/ui/fields";
import { authApi } from "@/lib/api";

export default function ForgotPasswordPage() {
  const [email, setEmail] = useState("");
  const [sent, setSent] = useState(false);

  async function onSubmit(e: React.FormEvent) {
    e.preventDefault();
    // Same answer whether the account exists or not
    await authApi.forgotPassword(email).catch(() => {});
    setSent(true);
  }

  return (
    <form className="col gap-24" onSubmit={onSubmit}>
      <Link href="/login" className="row gap-8 t-sm"><ArrowLeft size={16} aria-hidden="true" /> Retour à la connexion</Link>
      <div className="col gap-8">
        <h1 className="t-h1">Mot de passe oublié</h1>
        <p className="muted">Saisissez votre e-mail, nous vous enverrons un lien de réinitialisation.</p>
      </div>
      {sent ? (
        <div className="banner" role="status">
          <CheckCircle2 size={20} aria-hidden="true" />
          <span>Si un compte existe pour cette adresse, un lien vient d’être envoyé. Pensez à vérifier vos courriers indésirables.</span>
        </div>
      ) : (
        <>
          <Field id="email" label="Adresse e-mail">
            <input id="email" className="input" type="email" autoComplete="email" required value={email} onChange={(e) => setEmail(e.target.value)} />
          </Field>
          <button type="submit" className="btn btn-primary btn-lg btn-block" disabled={!email}>Envoyer le lien</button>
        </>
      )}
    </form>
  );
}
