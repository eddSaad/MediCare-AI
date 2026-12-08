import { AlertCircle } from "lucide-react";

interface FieldProps {
  id: string;
  label: string;
  error?: string;
  hint?: string;
  // Shows the "Mis à jour" badge when the value differs from the last record
  updated?: boolean;
  className?: string;
  children: React.ReactNode;
}

/** Label + control + error or hint. */
export function Field({ id, label, error, hint, updated, className = "", children }: FieldProps) {
  return (
    <div className={`field ${error ? "is-invalid" : ""} ${className}`}>
      <div className="field-top">
        <label className="label" htmlFor={id}>{label}</label>
        {updated && <span className="badge badge-upd">Mis à jour</span>}
      </div>
      {children}
      {error ? (
        <span className="err" id={`${id}-error`}>
          <AlertCircle size={16} aria-hidden="true" /> {error}
        </span>
      ) : (
        hint && <span className="hint">{hint}</span>
      )}
    </div>
  );
}

interface NumberInputProps {
  id: string;
  value: number | null;
  onChange: (value: number | null) => void;
  unit?: string;
  step?: number;
  invalid?: boolean;
}

export function NumberInput({ id, value, onChange, unit, step = 0.1, invalid }: NumberInputProps) {
  return (
    <div className="input-wrap">
      <input
        id={id}
        className="input"
        type="number"
        inputMode="decimal"
        step={step}
        value={value ?? ""}
        aria-invalid={invalid}
        aria-describedby={invalid ? `${id}-error` : undefined}
        onChange={(e) => onChange(e.target.value === "" ? null : Number(e.target.value))}
      />
      {unit && <span className="suffix">{unit}</span>}
    </div>
  );
}

interface ChoiceGroupProps<T extends string | boolean> {
  name: string;
  options: { value: T; label: string }[];
  value: T | null;
  onChange: (value: T) => void;
  stack?: boolean;
}

/** Radio-like buttons (Oui / Non, education levels...). */
export function ChoiceGroup<T extends string | boolean>({ name, options, value, onChange, stack }: ChoiceGroupProps<T>) {
  return (
    <div className={`choices ${stack ? "stack" : ""}`} role="radiogroup" aria-labelledby={`${name}-label`} id={name}>
      {options.map((option) => (
        <button
          key={String(option.value)}
          type="button"
          role="radio"
          aria-checked={value === option.value}
          className={`choice ${value === option.value ? "on" : ""}`}
          onClick={() => onChange(option.value)}
        >
          <span className="choice-dot" aria-hidden="true" />
          {option.label}
        </button>
      ))}
    </div>
  );
}

export const YES_NO = [
  { value: true, label: "Oui" },
  { value: false, label: "Non" },
];
