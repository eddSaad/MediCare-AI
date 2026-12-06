import { Info } from "lucide-react";

export function Disclaimer({ short = false }: { short?: boolean }) {
  return (
    <p className="disclaimer">
      <Info size={18} aria-hidden="true" />
      {short
        ? "Estimation du risque, pas un diagnostic médical."
        : "Ceci est une estimation du risque, pas un diagnostic médical. Consultez un médecin."}
    </p>
  );
}
