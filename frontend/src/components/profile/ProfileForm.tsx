"use client";

import { useState } from "react";
import { ChoiceGroup, Field } from "@/components/ui/fields";
import { ErrorBanner } from "@/components/ui/states";
import { useAuth } from "@/context/AuthContext";
import { ApiError, profileApi } from "@/lib/api";
import { EDUCATION_LABELS, GENDER_LABELS, options } from "@/lib/labels";
import type { Profile, ProfileRequest } from "@/lib/types";

const EMPTY: ProfileRequest = { firstName: null, lastName: null, birthDate: null, gender: null, educationLevel: null, phone: null, city: null };

function toRequest(profile: Profile | null): ProfileRequest {
  if (!profile) return EMPTY;
  const { firstName, lastName, birthDate, gender, educationLevel, phone, city } = profile;
  return { firstName, lastName, birthDate, gender, educationLevel, phone, city };
}

function ageFrom(birthDate: string | null) {
  if (!birthDate) return null;
  const birth = new Date(birthDate);
  const now = new Date();
  const hadBirthday = now.getMonth() > birth.getMonth() || (now.getMonth() === birth.getMonth() && now.getDate() >= birth.getDate());
  return now.getFullYear() - birth.getFullYear() - (hadBirthday ? 0 : 1);
}

/** Completion shown live while typing (same 7 fields as the backend). */
function completion(form: ProfileRequest) {
  const filled = Object.values(form).filter((value) => value !== null && value !== "").length;
  return Math.round((filled * 100) / 7);
}

interface ProfileFormProps {
  submitLabel: string;
  onSaved?: (profile: Profile) => void;
  secondaryAction?: React.ReactNode;
}

/** Profile fields in three sections: identity, education, contact. */
export function ProfileForm({ submitLabel, onSaved, secondaryAction }: ProfileFormProps) {
  const { profile, setProfile } = useAuth();
  const [form, setForm] = useState<ProfileRequest>(() => toRequest(profile));
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [saving, setSaving] = useState(false);
  const [message, setMessage] = useState("");

  const set = <K extends keyof ProfileRequest>(key: K, value: ProfileRequest[K]) => setForm((f) => ({ ...f, [key]: value }));
  const text = (key: "firstName" | "lastName" | "phone" | "city") => ({
    id: key,
    className: "input",
    value: form[key] ?? "",
    onChange: (e: React.ChangeEvent<HTMLInputElement>) => set(key, e.target.value || null),
  });
  const age = ageFrom(form.birthDate);

  async function onSubmit(e: React.FormEvent) {
    e.preventDefault();
    setSaving(true);
    setErrors({});
    setMessage("");
    try {
      const saved = await profileApi.update(form);
      setProfile(saved);
      setMessage("Profil enregistré.");
      onSaved?.(saved);
    } catch (err) {
      if (err instanceof ApiError && err.details.length) {
        setErrors(Object.fromEntries(err.details.map((d) => [d.field, d.field === "phone" ? "Numéro de téléphone invalide." : "Valeur invalide."])));
      } else {
        setErrors({ form: "Enregistrement impossible, réessayez." });
      }
    } finally {
      setSaving(false);
    }
  }

  return (
    <form className="col gap-24" onSubmit={onSubmit} noValidate>
      {errors.form && <ErrorBanner message={errors.form} />}

      <section className="card card-pad col gap-16">
        <div className="row between"><h2 className="t-h2">Identité</h2><span className="t-xs subtle">1 / 3</span></div>
        <div className="form-grid">
          <Field id="firstName" label="Prénom"><input {...text("firstName")} autoComplete="given-name" /></Field>
          <Field id="lastName" label="Nom"><input {...text("lastName")} autoComplete="family-name" /></Field>
          <Field id="birthDate" label="Date de naissance" error={errors.birthDate} hint={age !== null ? `Âge calculé : ${age} ans` : undefined}>
            <input id="birthDate" className="input" type="date" value={form.birthDate ?? ""} onChange={(e) => set("birthDate", e.target.value || null)} />
          </Field>
          <Field id="gender" label="Sexe">
            <ChoiceGroup name="gender" options={options(GENDER_LABELS)} value={form.gender} onChange={(v) => set("gender", v)} />
          </Field>
        </div>
      </section>

      <section className="card card-pad col gap-16">
        <div className="row between"><h2 className="t-h2">Niveau d’études</h2><span className="t-xs subtle">2 / 3</span></div>
        <ChoiceGroup name="educationLevel" stack options={options(EDUCATION_LABELS)} value={form.educationLevel} onChange={(v) => set("educationLevel", v)} />
      </section>

      <section className="card card-pad col gap-16">
        <div className="row between"><h2 className="t-h2">Coordonnées</h2><span className="t-xs subtle">3 / 3</span></div>
        <div className="form-grid">
          <Field id="phone" label="Téléphone" error={errors.phone}><input {...text("phone")} type="tel" autoComplete="tel" placeholder="+212 6 12 34 56 78" /></Field>
          <Field id="city" label="Ville"><input {...text("city")} autoComplete="address-level2" /></Field>
        </div>
      </section>

      <div className="card card-pad col gap-12">
        <div className="row between"><span className="strong">Profil complété</span><span className="strong">{completion(form)} %</span></div>
        <div className="progress"><span style={{ width: `${completion(form)}%` }} /></div>
      </div>

      <div className="row-wrap between">
        {message ? <span className="t-sm muted" role="status">{message}</span> : <span />}
        <div className="row-wrap">
          {secondaryAction}
          <button type="submit" className="btn btn-primary btn-lg" disabled={saving}>{saving ? "Enregistrement…" : submitLabel}</button>
        </div>
      </div>
    </form>
  );
}
