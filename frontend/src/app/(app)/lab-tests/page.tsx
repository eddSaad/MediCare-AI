"use client";

import { useState } from "react";
import { FlaskConical, Pencil, Plus, Trash2 } from "lucide-react";
import { ChoiceGroup, Field, NumberInput } from "@/components/ui/fields";
import { Dialog } from "@/components/ui/Dialog";
import { Sparkline } from "@/components/ui/Sparkline";
import { EmptyState, ErrorBanner, PageHeader, Skeleton } from "@/components/ui/states";
import { ApiError, labTestApi } from "@/lib/api";
import { formatDate, formatNumber, today } from "@/lib/format";
import { LAB_TEST_LABELS, LAB_TEST_RANGES, options } from "@/lib/labels";
import { useLoad } from "@/lib/useLoad";
import type { LabTest, LabTestRequest, LabTestType } from "@/lib/types";
import { RequireSession } from "@/components/layout/RequireSession";

type Editing = { test?: LabTest } | null;
// The value is empty until the user types it
type LabTestForm = Omit<LabTestRequest, "value"> & { value: number | null };

export default function LabTestsPage() {
  return (
    <RequireSession>
      <LabTests />
    </RequireSession>
  );
}

function LabTests() {
  const { data: tests, error, loading, reload } = useLoad(labTestApi.list);
  const [editing, setEditing] = useState<Editing>(null);
  const [deleting, setDeleting] = useState<LabTest | null>(null);

  if (loading && !tests) return <Skeleton height={200} count={2} />;
  if (error || !tests) return <ErrorBanner message="Impossible de charger vos analyses." />;

  const addButton = (
    <button type="button" className="btn btn-primary" onClick={() => setEditing({})}>
      <Plus size={18} aria-hidden="true" /> Ajouter une analyse
    </button>
  );

  return (
    <>
      <PageHeader title="Analyses" subtitle="Résultats de laboratoire réalisés ailleurs. Les derniers servent à préremplir vos évaluations." actions={addButton} />

      {tests.length === 0 ? (
        <section className="card">
          <EmptyState
            icon={<FlaskConical size={28} />}
            title="Aucune analyse enregistrée"
            text="Ajoutez votre HbA1c ou votre glycémie à jeun. Elles seront reprises automatiquement dans votre prochaine évaluation."
            action={addButton}
          />
        </section>
      ) : (
        (Object.keys(LAB_TEST_LABELS) as LabTestType[]).map((type) => (
          <TypeSection
            key={type}
            type={type}
            tests={tests.filter((t) => t.type === type)}
            onEdit={(test) => setEditing({ test })}
            onDelete={setDeleting}
          />
        ))
      )}

      {editing && (
        <LabTestDialog
          test={editing.test}
          onClose={() => setEditing(null)}
          onSaved={() => {
            setEditing(null);
            reload();
          }}
        />
      )}

      {deleting && (
        <Dialog title="Supprimer cette analyse ?" onClose={() => setDeleting(null)}>
          <p className="muted">
            {LAB_TEST_LABELS[deleting.type]} du {formatDate(deleting.takenOn)} ({formatNumber(deleting.value)} {deleting.unit}). Cette action est définitive.
          </p>
          <div className="row" style={{ justifyContent: "flex-end" }}>
            <button type="button" className="btn btn-secondary" onClick={() => setDeleting(null)}>Annuler</button>
            <button
              type="button"
              className="btn btn-danger"
              onClick={async () => {
                await labTestApi.delete(deleting.id);
                setDeleting(null);
                reload();
              }}
            >
              Supprimer
            </button>
          </div>
        </Dialog>
      )}
    </>
  );
}

/** One test type: last value, trend and the full list. */
function TypeSection({ type, tests, onEdit, onDelete }: { type: LabTestType; tests: LabTest[]; onEdit: (t: LabTest) => void; onDelete: (t: LabTest) => void }) {
  if (!tests.length) return null;
  const { unit } = LAB_TEST_RANGES[type];
  const chronological = [...tests].reverse();

  return (
    <section className="card card-pad col gap-16">
      <div className="row-wrap between">
        <div className="col gap-4">
          <h2 className="t-h2">{LAB_TEST_LABELS[type]}</h2>
          <span className="t-sm subtle">{tests.length} résultat(s) · unité : {unit}</span>
        </div>
        <div className="col" style={{ alignItems: "flex-end" }}>
          <span className="t-label">Dernière valeur</span>
          <span className="t-num">{formatNumber(tests[0].value)} <span className="t-sm subtle">{unit}</span></span>
        </div>
      </div>
      {tests.length > 1 && <Sparkline values={chronological.map((t) => t.value)} height={64} label={`Évolution ${LAB_TEST_LABELS[type]}`} />}
      <div className="table-box">
        <table className="table">
          <thead>
            <tr>
              <th scope="col">Date</th>
              <th scope="col" className="num">Valeur</th>
              <th scope="col">Note</th>
              <th scope="col">Actions</th>
            </tr>
          </thead>
          <tbody>
            {tests.map((t) => (
              <tr key={t.id}>
                <td className="strong">{formatDate(t.takenOn)}</td>
                <td className="num">{formatNumber(t.value)} {t.unit}</td>
                <td className="muted">{t.note ?? "—"}</td>
                <td>
                  <div className="row gap-4">
                    <button type="button" className="btn btn-ghost btn-icon" aria-label="Modifier" onClick={() => onEdit(t)}><Pencil size={18} /></button>
                    <button type="button" className="btn btn-ghost btn-icon" aria-label="Supprimer" onClick={() => onDelete(t)}><Trash2 size={18} /></button>
                  </div>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </section>
  );
}

/** Add or edit a lab test. */
function LabTestDialog({ test, onClose, onSaved }: { test?: LabTest; onClose: () => void; onSaved: () => void }) {
  const [form, setForm] = useState<LabTestForm>({
    type: test?.type ?? "HBA1C",
    value: test?.value ?? null,
    takenOn: test?.takenOn ?? today(),
    note: test?.note ?? null,
  });
  const [error, setError] = useState("");
  const [saving, setSaving] = useState(false);
  const range = LAB_TEST_RANGES[form.type];
  const valueError = form.value !== null && (form.value < range.min || form.value > range.max)
    ? `Entre ${range.min} et ${range.max} ${range.unit}.`
    : undefined;

  async function onSubmit(e: React.FormEvent) {
    e.preventDefault();
    if (form.value === null || valueError) return;
    const request: LabTestRequest = { ...form, value: form.value };
    setSaving(true);
    try {
      await (test ? labTestApi.update(test.id, request) : labTestApi.create(request));
      onSaved();
    } catch (err) {
      setError(err instanceof ApiError && err.details.length ? err.details[0].message : "Enregistrement impossible.");
      setSaving(false);
    }
  }

  return (
    <Dialog title={test ? "Modifier l’analyse" : "Ajouter une analyse"} onClose={onClose}>
      <form className="col gap-16" onSubmit={onSubmit}>
        {error && <ErrorBanner message={error} />}
        <Field id="type" label="Type d’analyse" hint="D’autres types d’analyses seront ajoutés prochainement.">
          <ChoiceGroup name="type" options={options(LAB_TEST_LABELS)} value={form.type} onChange={(type) => setForm({ ...form, type })} />
        </Field>
        <Field id="value" label="Valeur" error={valueError} hint={`Entre ${range.min} et ${range.max} ${range.unit}.`}>
          <NumberInput id="value" value={form.value} unit={range.unit} invalid={!!valueError} onChange={(value) => setForm({ ...form, value })} />
        </Field>
        <Field id="takenOn" label="Date du prélèvement">
          <input id="takenOn" className="input" type="date" max={today()} value={form.takenOn} onChange={(e) => setForm({ ...form, takenOn: e.target.value })} />
        </Field>
        <Field id="note" label="Note (facultatif)">
          <input id="note" className="input" maxLength={255} value={form.note ?? ""} onChange={(e) => setForm({ ...form, note: e.target.value || null })} />
        </Field>
        <div className="row" style={{ justifyContent: "flex-end" }}>
          <button type="button" className="btn btn-secondary" onClick={onClose}>Annuler</button>
          <button type="submit" className="btn btn-primary" disabled={saving || form.value === null || !!valueError || !form.takenOn}>Enregistrer</button>
        </div>
      </form>
    </Dialog>
  );
}
