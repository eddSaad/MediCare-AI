import { AlertTriangle } from "lucide-react";

export function EmptyState({ icon, title, text, action }: { icon: React.ReactNode; title: string; text: string; action?: React.ReactNode }) {
  return (
    <div className="empty">
      <span className="empty-ico" aria-hidden="true">{icon}</span>
      <h3 className="t-h3">{title}</h3>
      <p className="muted" style={{ maxWidth: 420 }}>{text}</p>
      {action}
    </div>
  );
}

/** Loading placeholder blocks. */
export function Skeleton({ height = 120, count = 1 }: { height?: number; count?: number }) {
  return (
    <div className="col gap-16" aria-busy="true" aria-label="Chargement">
      {Array.from({ length: count }, (_, i) => (
        <div key={i} className="sk" style={{ height }} />
      ))}
    </div>
  );
}

export function ErrorBanner({ message }: { message: string }) {
  return (
    <div className="banner banner-error" role="alert">
      <AlertTriangle size={20} aria-hidden="true" />
      <span>{message}</span>
    </div>
  );
}

export function PageHeader({ title, subtitle, actions }: { title: string; subtitle?: string; actions?: React.ReactNode }) {
  return (
    <div className="row-wrap between">
      <div className="col gap-4">
        <h1 className="t-h1">{title}</h1>
        {subtitle && <p className="muted">{subtitle}</p>}
      </div>
      {actions}
    </div>
  );
}
