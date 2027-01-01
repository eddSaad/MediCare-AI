// Display helpers, French formatting

const dateFormat = new Intl.DateTimeFormat("fr-FR", { day: "numeric", month: "short", year: "numeric" });
const monthFormat = new Intl.DateTimeFormat("fr-FR", { month: "short", year: "numeric" });

export const formatDate = (value: string | null | undefined) => (value ? dateFormat.format(new Date(value)) : "—");

export const formatMonth = (value: string) => monthFormat.format(new Date(value));

export function formatNumber(value: number | null | undefined, digits = 1) {
  if (value === null || value === undefined) return "—";
  return value.toLocaleString("fr-FR", { maximumFractionDigits: digits });
}

/** 0.42 -> "42 / 100": a score, not a percentage, because the model is not calibrated. */
export const formatScore = (probability: number) => `${Math.round(probability * 100)}\u00a0/\u00a0100`;

export function initials(firstName?: string | null, lastName?: string | null, fallback = "?") {
  const value = `${firstName?.[0] ?? ""}${lastName?.[0] ?? ""}`.toUpperCase();
  return value || fallback.slice(0, 2).toUpperCase();
}

/** Today as YYYY-MM-DD (for date inputs). */
export const today = () => new Date().toISOString().slice(0, 10);

export function bmi(heightCm?: number | null, weightKg?: number | null) {
  if (!heightCm || !weightKg) return null;
  return weightKg / (heightCm / 100) ** 2;
}
