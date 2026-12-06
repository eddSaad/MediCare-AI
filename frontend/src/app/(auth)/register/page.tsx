"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { useAuth } from "@/context/AuthContext";
import { Field } from "@/components/ui/fields";
import { ErrorBanner } from "@/components/ui/states";
import { ApiError } from "@/lib/api";

// Same rule as the backend: 8 characters minimum, including a digit
const isStrongEnough = (password: string) => password.length >= 8 && /\d/.test(password);

export default function RegisterPage() {
  const { register } = useAuth();
  const router = useRouter();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [confirm, setConfirm] = useState("");
  const [accepted, setAccepted] = useState(false);
  const [submitted, setSubmitted] = useState(false);
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(false);

  const passwordError = submitted && !isStrongEnough(password) ? "8 caractères minimum, dont un chiffre." : undefined;
  const confirmError = submitted && confirm !== password ? "Les mots de passe ne correspondent pas." : undefined;

  async function onSubmit(e: React.FormEvent) {
    e.preventDefault();
    setSubmitted(true);
    if (!isStrongEnough(password) || confirm !== password || !accepted) return;
    setError("");
    setLoading(true);
    try {
      await register(email, password);
      router.push("/onboarding");
    } catch (err) {
      setError(err instanceof ApiError && err.code === "email_taken"
        ? "Un compte existe déjà pour cette adresse."
        : "Inscription impossible. Vérifiez l’adresse e-mail.");
      setLoading(false);
    }
  }

  return (
    <form className="col gap-24" onSubmit={onSubmit} noValidate>
      <div className="col gap-8">
        <h1 className="t-h1">Créer un compte</h1>
        <p className="muted">Gratuit. Vous compléterez votre profil juste après.</p>
      </div>
      {error && <ErrorBanner message={error} />}
      <Field id="email" label="Adresse e-mail">
        <input id="email" className="input" type="email" autoComplete="email" value={email} onChange={(e) => setEmail(e.target.value)} />
      </Field>
      <Field id="password" label="Mot de passe" error={passwordError} hint="8 caractères minimum, dont un chiffre.">
        <input id="password" className="input" type="password" autoComplete="new-password" value={password} onChange={(e) => setPassword(e.target.value)} />
      </Field>
      <Field id="confirm" label="Confirmer le mot de passe" error={confirmError}>
        <input id="confirm" className="input" type="password" autoComplete="new-password" value={confirm} onChange={(e) => setConfirm(e.target.value)} />
      </Field>
      <label className="checkbox">
        <input type="checkbox" checked={accepted} onChange={(e) => setAccepted(e.target.checked)} />
        J’accepte les conditions d’utilisation et la politique de confidentialité.
      </label>
      <button type="submit" className="btn btn-primary btn-lg btn-block" disabled={loading || !email || !accepted}>
        {loading ? "Création…" : "Créer mon compte"}
      </button>
      <p className="t-sm muted" style={{ textAlign: "center" }}>
        Déjà inscrit ? <Link href="/login">Se connecter</Link>
      </p>
    </form>
  );
}
