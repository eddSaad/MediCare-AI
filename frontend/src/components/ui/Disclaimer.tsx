import { Info } from "lucide-react";

export function Disclaimer({ short = false }: { short?: boolean }) {
  return (
    <p className="disclaimer">
      <Info size={18} aria-hidden="true" />
      {short
        ? "Score de risque, pas un diagnostic médical."
        : "Ceci est un score de risque, pas un diagnostic médical ni une probabilité d’avoir un diabète. Consultez un médecin."}
    </p>
  );
}
