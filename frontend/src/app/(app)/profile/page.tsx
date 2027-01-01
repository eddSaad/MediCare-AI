"use client";

import { useState } from "react";
import { LogOut } from "lucide-react";
import { useAuth } from "@/context/AuthContext";
import { useTheme, type ThemeChoice } from "@/context/ThemeContext";
import { ProfileForm } from "@/components/profile/ProfileForm";
import { ChoiceGroup, Field } from "@/components/ui/fields";
import { ErrorBanner, PageHeader } from "@/components/ui/states";
import { ApiError, accountApi, tokenStore } from "@/lib/api";
import { formatMonth, initials } from "@/lib/format";
import { ROLE_LABELS } from "@/lib/labels";
import { RequireSession } from "@/components/layout/RequireSession";

const THEMES: { value: ThemeChoice; label: string }[] = [
  { value: "light", label: "Clair" },
  { value: "dark", label: "Sombre" },
  { value: "system", label: "Système" },
];

export default function ProfilePage() {
  return (
    <RequireSession>
      <Profile />
    </RequireSession>
  );
}

function Profile() {
  const { user, profile, logout } = useAuth();
  const { theme, setTheme } = useTheme();
  const name = [profile?.firstName, profile?.lastName].filter(Boolean).join(" ") || "Mon compte";

  return (
    <>
      <PageHeader title="Profil et paramètres" subtitle="Ces informations préremplissent vos évaluations." />
      <div className="row-wrap gap-24" style={{ alignItems: "flex-start" }}>
        <div className="col gap-24" style={{ flex: "2 1 520px", minWidth: 0 }}>
          <ProfileForm submitLabel="Enregistrer les modifications" />
          <PasswordCard />
          <DeleteAccountCard />
        </div>

        <aside className="col gap-24" style={{ flex: "1 1 280px" }}>
          <section className="card card-pad col gap-16">
            <div className="row gap-12">
              <span className="avatar avatar-lg">{initials(profile?.firstName, profile?.lastName, user!.email)}</span>
              <div className="col">
                <span className="t-h3">{name}</span>
                <span className="t-sm muted" style={{ wordBreak: "break-all" }}>{user!.email}</span>
              </div>
            </div>
            <dl className="col gap-8" style={{ margin: 0 }}>
              <div className="row between"><dt className="muted">Rôle</dt><dd style={{ margin: 0 }}>{ROLE_LABELS[user!.role]}</dd></div>
              <div className="row between"><dt className="muted">Statut</dt><dd style={{ margin: 0 }}><span className="badge risk-low">Actif</span></dd></div>
              <div className="row between"><dt className="muted">Membre depuis</dt><dd style={{ margin: 0 }}>{formatMonth(user!.createdAt)}</dd></div>
            </dl>
          </section>

          <section className="card card-pad col gap-12">
            <h2 className="t-h3" id="theme-label">Apparence</h2>
            <ChoiceGroup name="theme" options={THEMES} value={theme} onChange={setTheme} />
          </section>

          <button type="button" className="btn btn-secondary" onClick={logout}><LogOut size={18} aria-hidden="true" /> Se déconnecter</button>
        </aside>
      </div>
    </>
  );
}

function PasswordCard() {
  const [current, setCurrent] = useState("");
  const [next, setNext] = useState("");
  const [confirm, setConfirm] = useState("");
  const [message, setMessage] = useState("");
  const [error, setError] = useState("");

  const weak = next !== "" && (next.length < 8 || !/\d/.test(next));
  const mismatch = confirm !== "" && confirm !== next;

  async function onSubmit(e: React.FormEvent) {
    e.preventDefault();
    setError("");
    setMessage("");
    try {
      // The old token stops working everywhere, this device continues with the new one
      const { token } = await accountApi.changePassword(current, next);
      tokenStore.set(token);
      setCurrent("");
      setNext("");
      setConfirm("");
      setMessage("Mot de passe modifié. Vos autres appareils sont déconnectés.");
    } catch (err) {
      setError(err instanceof ApiError && err.details[0]?.field === "currentPassword"
        ? "Le mot de passe actuel est incorrect."
        : "Modification impossible.");
    }
  }

  return (
    <form className="card card-pad col gap-16" onSubmit={onSubmit}>
      <h2 className="t-h2">Mot de passe</h2>
      {error && <ErrorBanner message={error} />}
      <div className="form-grid">
        <Field id="currentPassword" label="Mot de passe actuel">
          <input id="currentPassword" className="input" type="password" autoComplete="current-password" value={current} onChange={(e) => setCurrent(e.target.value)} />
        </Field>
        <Field id="newPassword" label="Nouveau mot de passe" error={weak ? "8 caractères minimum, dont un chiffre." : undefined} hint="8 caractères minimum, dont un chiffre.">
          <input id="newPassword" className="input" type="password" autoComplete="new-password" value={next} onChange={(e) => setNext(e.target.value)} />
        </Field>
        <Field id="confirmPassword" label="Confirmer" error={mismatch ? "Les mots de passe ne correspondent pas." : undefined}>
          <input id="confirmPassword" className="input" type="password" autoComplete="new-password" value={confirm} onChange={(e) => setConfirm(e.target.value)} />
        </Field>
      </div>
      <div className="row between">
        <span className="t-sm muted" role="status">{message}</span>
        <button type="submit" className="btn btn-secondary" disabled={!current || !next || weak || confirm !== next}>Changer le mot de passe</button>
      </div>
    </form>
  );
}

function DeleteAccountCard() {
  const { logout } = useAuth();
  const [confirmation, setConfirmation] = useState("");

  async function onDelete() {
    await accountApi.delete();
    logout();
  }

  return (
    <section className="card card-pad col gap-16" style={{ borderColor: "var(--high)" }}>
      <h2 className="t-h2">Supprimer mon compte</h2>
      <p className="muted">
        Votre profil, vos évaluations, vos mesures et vos analyses seront supprimés définitivement. Cette action est irréversible.
      </p>
      <Field id="deleteConfirmation" label="Pour confirmer, saisissez SUPPRIMER">
        <input id="deleteConfirmation" className="input" value={confirmation} onChange={(e) => setConfirmation(e.target.value)} />
      </Field>
      <button type="button" className="btn btn-danger" style={{ alignSelf: "flex-start" }} disabled={confirmation !== "SUPPRIMER"} onClick={onDelete}>
        Supprimer définitivement
      </button>
    </section>
  );
}
