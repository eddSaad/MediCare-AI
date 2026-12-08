"use client";

import { useState, type FormEvent } from "react";
import { Field } from "@/components/ui/fields";
import { ErrorBanner } from "@/components/ui/states";
import { ApiError, nutritionApi } from "@/lib/api";
import { formatDate } from "@/lib/format";
import { options } from "@/lib/labels";
import type {
  NutritionAllergyStatus, NutritionBudgetLevel, NutritionProfile, NutritionProfileData,
  NutritionScreening, NutritionScreeningAnswer,
} from "@/lib/types";
import {
  ALLERGEN_LABELS, ALLERGY_STATUS_LABELS, BUDGET_LABELS, EMPTY_NUTRITION_PROFILE, FOOD_LABELS,
  OBJECTIVE_LABELS, RESTRICTION_LABELS, SCREENING_LABELS, SCREENING_QUESTIONS,
} from "./profile-options";
import styles from "./NutritionProfileForm.module.css";

type Errors = Record<string, string>;

const RULE_MESSAGES: Record<string, string> = {
  required_if_declared: "Sélectionnez au moins un allergène déclaré.",
  incompatible_allergy_status: "Vérifiez la déclaration d’allergies.",
  incompatible_objectives: "Choisissez le maintien ou la perte de poids.",
  duplicate: "Sélectionnez chaque objectif une seule fois.",
  not_null: "Renseignez ce champ.",
  digits: "Saisissez un montant avec deux décimales au maximum.",
};

function checklistOptions<T extends string>(labels: Record<T, string>, values: T[]) {
  const known = options(labels);
  return [...known, ...values.filter((value) => !Object.hasOwn(labels, value))
    .map((value) => ({ value, label: value }))];
}

function Checklist<T extends string>({ name, label, choices, selected, onChange, error }: {
  name: string;
  label: string;
  choices: { value: T; label: string }[];
  selected: T[];
  onChange: (selected: T[]) => void;
  error?: string;
}) {
  return (
    <fieldset className={styles.fieldset} aria-describedby={error ? `${name}-error` : undefined}>
      <legend className="label">{label}</legend>
      {error && <p className="err" id={`${name}-error`}>{error}</p>}
      <div className={styles.checklist}>
        {choices.map(({ value, label }) => (
          <label key={value} className={styles.check}>
            <input
              type="checkbox"
              name={name}
              value={value}
              checked={selected.includes(value)}
              onChange={(event) => onChange(event.target.checked
                ? [...selected, value]
                : selected.filter((item) => item !== value))}
            />
            <span>{label}</span>
          </label>
        ))}
      </div>
    </fieldset>
  );
}

function SelectOptions<T extends string>({ labels }: { labels: Record<T, string> }) {
  return options(labels).map(({ value, label }) => <option key={value} value={value}>{label}</option>);
}

export function NutritionProfileForm({ initial, onSaved }: {
  initial: NutritionProfile;
  onSaved?: (profile: NutritionProfile) => void;
}) {
  const [saved, setSaved] = useState(initial);
  const [profile, setProfile] = useState(initial.profile ?? EMPTY_NUTRITION_PROFILE);
  const [errors, setErrors] = useState<Errors>({});
  const [operation, setOperation] = useState<"save" | "reload" | null>(null);
  const [conflict, setConflict] = useState(false);
  const [message, setMessage] = useState("");
  const [failure, setFailure] = useState("");

  function set<K extends keyof NutritionProfileData>(key: K, value: NutritionProfileData[K]) {
    setProfile((current) => ({ ...current, [key]: value }));
    setMessage("");
  }

  function fieldProps(name: string) {
    return {
      id: name,
      className: "input",
      "aria-invalid": Boolean(errors[name]),
      "aria-describedby": errors[name] ? `${name}-error` : undefined,
    };
  }

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (operation || conflict) return;

    const validation: Errors = {};
    if (!profile.objectives.length) validation.objectives = "Sélectionnez au moins un objectif.";
    if (profile.objectives.includes("WEIGHT_MAINTENANCE") && profile.objectives.includes("WEIGHT_LOSS")) {
      validation.objectives = RULE_MESSAGES.incompatible_objectives;
    }
    if (profile.allergyStatus === "DECLARED" && !profile.allergies.length) {
      validation.allergies = RULE_MESSAGES.required_if_declared;
    }
    setErrors(validation);
    setMessage("");
    if (Object.keys(validation).length) {
      setFailure("Vérifiez les champs signalés.");
      return;
    }
    setFailure("");
    setOperation("save");
    try {
      const response = await nutritionApi.updateProfile(saved.version, {
        ...profile, allergies: profile.allergyStatus === "NONE" ? [] : profile.allergies,
      });
      setSaved(response);
      setProfile(response.profile ?? EMPTY_NUTRITION_PROFILE);
      onSaved?.(response);
      setMessage("Profil nutritionnel enregistré.");
    } catch (error) {
      if (error instanceof ApiError && error.code === "nutrition_profile_version_conflict") {
        setConflict(true);
        setFailure("Ce profil a été modifié ailleurs. Recharger remplacera vos modifications non enregistrées.");
      } else if (error instanceof ApiError && error.details.length) {
        setErrors(Object.fromEntries(error.details.map(({ field, rule }) => [
          field.replace(/^profile\./, "").replace(/\[.*$/, ""), RULE_MESSAGES[rule] ?? "Valeur invalide.",
        ])));
        setFailure("Le serveur a refusé certains champs. Vérifiez les valeurs signalées.");
      } else {
        setFailure("Enregistrement impossible. Vos modifications sont toujours dans le formulaire.");
      }
    } finally {
      setOperation(null);
    }
  }

  async function reloadSaved() {
    setOperation("reload");
    try {
      const latest = await nutritionApi.getProfile();
      setSaved(latest);
      setProfile(latest.profile ?? EMPTY_NUTRITION_PROFILE);
      setConflict(false);
      setErrors({});
      setFailure("");
      onSaved?.(latest);
      setMessage("Dernière version chargée.");
    } catch {
      setFailure("Rechargement impossible. Vous pouvez réessayer.");
    } finally {
      setOperation(null);
    }
  }

  return (
    <form className="col gap-24" onSubmit={save} aria-busy={operation !== null}>
      <fieldset className={`${styles.fieldset} col gap-24`} disabled={operation !== null}>
        <section className="card card-pad col gap-16">
          <div className="row-wrap between">
            <h2 className="t-h2">Objectifs et préférences</h2>
            <span className="t-sm muted">
              {saved.configured ? `Mis à jour le ${formatDate(saved.updatedAt)}` : "Profil à compléter"}
            </span>
          </div>

          <Checklist name="objectives" label="Objectifs" choices={options(OBJECTIVE_LABELS)}
            selected={profile.objectives} onChange={(value) => set("objectives", value)} error={errors.objectives} />

          <div className="form-grid">
            <Field id="budgetLevel" label="Budget" error={errors.budgetLevel}>
              <select {...fieldProps("budgetLevel")} value={profile.budgetLevel}
                onChange={(event) => set("budgetLevel", event.target.value as NutritionBudgetLevel)}>
                <SelectOptions labels={BUDGET_LABELS} />
              </select>
            </Field>
            <Field id="budgetMad" label="Budget quotidien en MAD" hint="Facultatif" error={errors.budgetMad}>
              <input {...fieldProps("budgetMad")} type="number" inputMode="decimal" min="0.01" max="99999999.99"
                step="0.01" value={profile.budgetMad ?? ""}
                onChange={(event) => set("budgetMad", event.target.value === "" ? null : event.target.valueAsNumber)} />
            </Field>
            <Field id="cuisine" label="Cuisine préférée" error={errors.cuisine}>
              <select {...fieldProps("cuisine")} value={profile.cuisine ?? ""}
                onChange={(event) => set("cuisine", event.target.value || null)}>
                <option value="">Sans préférence</option>
                <option value="moroccan">Marocaine</option>
                {profile.cuisine && profile.cuisine !== "moroccan" && (
                  <option value={profile.cuisine}>{profile.cuisine}</option>
                )}
              </select>
            </Field>
            <Field id="cookingTimeMinutes" label="Temps de préparation maximal (min)" hint="Facultatif" error={errors.cookingTimeMinutes}>
              <input {...fieldProps("cookingTimeMinutes")} type="number" inputMode="numeric" min={0} max={180}
                step={1} value={profile.cookingTimeMinutes ?? ""}
                onChange={(event) => set("cookingTimeMinutes", event.target.value === "" ? null : event.target.valueAsNumber)} />
            </Field>
            <Field id="mealsPerDay" label="Repas par jour" error={errors.mealsPerDay}>
              <select {...fieldProps("mealsPerDay")} value={profile.mealsPerDay}
                onChange={(event) => set("mealsPerDay", event.target.value === "4" ? 4 : 3)}>
                <option value={3}>3 repas</option>
                <option value={4}>3 repas et une collation</option>
              </select>
            </Field>
          </div>
        </section>

        <section className="card card-pad col gap-16">
          <h2 className="t-h2">Allergies et restrictions</h2>
          <Field id="allergyStatus" label="Déclaration d’allergies" error={errors.allergyStatus}>
            <select {...fieldProps("allergyStatus")} value={profile.allergyStatus}
              onChange={(event) => set("allergyStatus", event.target.value as NutritionAllergyStatus)}>
              <SelectOptions labels={ALLERGY_STATUS_LABELS} />
            </select>
          </Field>
          {profile.allergyStatus !== "NONE" && (profile.allergyStatus === "DECLARED" || profile.allergies.length > 0) && (
            <Checklist name="allergies" label="Allergènes connus"
              choices={checklistOptions(ALLERGEN_LABELS, profile.allergies)}
              selected={profile.allergies} onChange={(value) => set("allergies", value)} error={errors.allergies} />
          )}
          <Checklist name="dietaryRestrictions" label="Restrictions alimentaires"
            choices={checklistOptions(RESTRICTION_LABELS, profile.dietaryRestrictions)}
            selected={profile.dietaryRestrictions} onChange={(value) => set("dietaryRestrictions", value)}
            error={errors.dietaryRestrictions} />
          <details className={styles.foods} open={errors.dislikedFoods ? true : undefined}>
            <summary>Aliments à éviter par préférence{profile.dislikedFoods.length > 0 ? ` (${profile.dislikedFoods.length})` : ""}</summary>
            <Checklist name="dislikedFoods" label="Aliments du catalogue"
              choices={checklistOptions(FOOD_LABELS, profile.dislikedFoods)} selected={profile.dislikedFoods}
              onChange={(value) => set("dislikedFoods", value)} error={errors.dislikedFoods} />
          </details>
        </section>

        <section className="card card-pad col gap-16">
          <div className="col gap-4">
            <h2 className="t-h2">Questions de sécurité</h2>
            <p className="muted">En cas de doute, choisissez « Je ne sais pas ».</p>
          </div>
          <div className="form-grid">
            {(Object.keys(SCREENING_QUESTIONS) as (keyof NutritionScreening)[]).map((key) => {
              const name = `screening.${key}`;
              return (
                <Field key={key} id={name} label={SCREENING_QUESTIONS[key]} error={errors[name]}>
                  <select {...fieldProps(name)} value={profile.screening[key]} onChange={(event) =>
                    set("screening", { ...profile.screening, [key]: event.target.value as NutritionScreeningAnswer })}>
                    <SelectOptions labels={SCREENING_LABELS} />
                  </select>
                </Field>
              );
            })}
          </div>
        </section>
      </fieldset>

      {failure && <ErrorBanner message={failure} />}
      <div className="row-wrap between gap-12">
        <p className="t-sm muted" role="status">{message}</p>
        {conflict ? (
          <button type="button" className="btn btn-secondary" onClick={reloadSaved} disabled={operation !== null}>
            {operation === "reload" ? "Chargement…" : "Recharger le profil enregistré"}
          </button>
        ) : (
          <button type="submit" className="btn btn-primary" disabled={operation !== null}>
            {operation === "save" ? "Enregistrement…" : "Enregistrer le profil nutritionnel"}
          </button>
        )}
      </div>
    </form>
  );
}
