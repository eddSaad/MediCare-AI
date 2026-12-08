import Link from "next/link";
import { Activity } from "lucide-react";

export function Logo({ href = "/" }: { href?: string }) {
  return (
    <Link href={href} className="logo">
      <span className="logo-mark" aria-hidden="true">
        <Activity size={20} />
      </span>
      MediCare AI
    </Link>
  );
}
