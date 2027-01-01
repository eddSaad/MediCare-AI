"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { useAuth } from "@/context/AuthContext";
import { Field } from "@/components/ui/fields";
import { ErrorBanner } from "@/components/ui/states";
import { ApiError } from "@/lib/api";

function loginError(err: unknown) {
  if (err instanceof ApiError) {
    if (err.code === "account_disabled") return "Ce compte est désactivé. Contactez un administrateur.";
    if (err.status === 429) return "Trop de tentatives. Réessayez dans quelques minutes.";
    if (err.status === 401 || err.status === 422) return "E-mail ou mot de passe incorrect.";
  }
  return "Connexion impossible pour le moment. Réessayez plus tard.";
}

export default function LoginPage() {
  const { login } = useAuth();
  const router = useRouter();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(false);

  async function onSubmit(e: React.FormEvent) {
    e.preventDefault();
    setError("");
    setLoading(true);
    try {
      const { profile } = await login(email, password);
      // An empty profile means the user never went through onboarding
      router.push(profile.completionPercent === 0 ? "/onboarding" : "/dashboard");
    } catch (err) {
      setError(loginError(err));
      setLoading(false);
    }
  }

  return (
    <form className="col gap-24" onSubmit={onSubmit} noValidate>
      <div className="col gap-8">
        <h1 className="t-h1">Connexion</h1>
        <p className="muted">Heureux de vous revoir.</p>
      </div>
      {error && <ErrorBanner message={error} />}
      <Field id="email" label="Adresse e-mail">
        <input id="email" className="input" type="email" autoComplete="email" required value={email} onChange={(e) => setEmail(e.target.value)} />
      </Field>
      <Field id="password" label="Mot de passe">
        <input id="password" className="input" type="password" autoComplete="current-password" required value={password} onChange={(e) => setPassword(e.target.value)} />
      </Field>
      <Link href="/forgot-password" className="t-sm" style={{ alignSelf: "flex-end" }}>Mot de passe oublié ?</Link>
      <button type="submit" className="btn btn-primary btn-lg btn-block" disabled={loading || !email || !password}>
        {loading ? "Connexion…" : "Se connecter"}
      </button>
      <p className="t-sm muted" style={{ textAlign: "center" }}>
        Pas encore de compte ? <Link href="/register">Créer un compte</Link>
      </p>
    </form>
  );
}
