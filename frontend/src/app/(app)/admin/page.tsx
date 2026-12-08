"use client";

import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { Search, Users } from "lucide-react";
import { useAuth } from "@/context/AuthContext";
import { Dialog } from "@/components/ui/Dialog";
import { EmptyState, ErrorBanner, PageHeader, Skeleton } from "@/components/ui/states";
import { ApiError, adminApi } from "@/lib/api";
import { formatDate, formatMonth, initials } from "@/lib/format";
import { ROLE_LABELS } from "@/lib/labels";
import { useLoad } from "@/lib/useLoad";
import type { AdminUser, Page, Role } from "@/lib/types";
import { RequireSession } from "@/components/layout/RequireSession";

interface Filters {
  search: string;
  role: Role | "";
  status: "" | "active" | "disabled";
  page: number;
}

/** User management, for administrators only. */
export default function AdminPage() {
  return (
    <RequireSession>
      <Admin />
    </RequireSession>
  );
}

function Admin() {
  const { user } = useAuth();
  const router = useRouter();
  const isAdmin = user?.role === "ADMIN";

  useEffect(() => {
    if (!isAdmin) router.replace("/dashboard");
  }, [isAdmin, router]);

  return isAdmin ? <AdminContent currentUserId={user!.id} /> : <Skeleton height={200} />;
}

function AdminContent({ currentUserId }: { currentUserId: number }) {
  const stats = useLoad(adminApi.stats);
  const [filters, setFilters] = useState<Filters>({ search: "", role: "", status: "", page: 0 });
  const [users, setUsers] = useState<Page<AdminUser> | null>(null);
  const [viewing, setViewing] = useState<AdminUser | null>(null);
  const [error, setError] = useState("");

  // Reload the list when filters change (small delay while typing a search)
  useEffect(() => {
    const timer = setTimeout(() => {
      adminApi
        .users({
          search: filters.search,
          role: filters.role || undefined,
          enabled: filters.status === "" ? undefined : filters.status === "active",
          page: filters.page,
        })
        .then(setUsers)
        .catch(() => setError("Impossible de charger les utilisateurs."));
    }, 250);
    return () => clearTimeout(timer);
  }, [filters]);

  const update = (next: Partial<Filters>) => setFilters((f) => ({ ...f, page: 0, ...next }));

  // Applies a change returned by the API to the list and the open dialog
  const applyChange = (changed: AdminUser) => {
    setUsers((page) => page && { ...page, content: page.content.map((u) => (u.id === changed.id ? changed : u)) });
    setViewing((v) => (v?.id === changed.id ? changed : v));
    stats.reload();
  };

  async function run(action: Promise<AdminUser>) {
    try {
      applyChange(await action);
    } catch (err) {
      setError(err instanceof ApiError && err.code === "self_change" ? "Vous ne pouvez pas modifier votre propre compte." : "Action impossible.");
    }
  }

  const s = stats.data;
  const computed = s ? s.lowRisk + s.mediumRisk + s.highRisk : 0;
  const share = (n: number) => (computed ? Math.round((n * 100) / computed) : 0);

  return (
    <>
      <PageHeader title="Utilisateurs" subtitle="Gérez les comptes, les rôles et l’accès à la plateforme." />
      {error && <ErrorBanner message={error} />}

      {s ? (
        <div className="grid-3">
          <div className="card card-pad col gap-4">
            <span className="t-label">Utilisateurs</span>
            <span className="t-num">{s.totalUsers}</span>
            <span className="t-sm muted">{s.activeUsers} actifs · {s.disabledUsers} désactivés</span>
          </div>
          <div className="card card-pad col gap-4">
            <span className="t-label">Évaluations</span>
            <span className="t-num">{s.totalAssessments}</span>
            <span className="t-sm muted">dont {s.previewAssessments} avec le modèle en aperçu</span>
          </div>
          <div className="card card-pad col gap-4">
            <span className="t-label">Administrateurs</span>
            <span className="t-num">{s.admins}</span>
            <span className="t-sm muted">rôle ADMIN</span>
          </div>
        </div>
      ) : (
        <Skeleton height={110} />
      )}

      {s && (
        <section className="card card-pad col gap-12">
          <div className="row between">
            <h2 className="t-h3">Répartition des niveaux de risque</h2>
            <span className="t-sm muted">{computed} évaluation(s) calculée(s)</span>
          </div>
          <div className="progress" style={{ display: "flex", height: 14 }} aria-hidden="true">
            <span style={{ width: `${share(s.lowRisk)}%`, background: "var(--low)", borderRadius: 0 }} />
            <span style={{ width: `${share(s.mediumRisk)}%`, background: "var(--med)", borderRadius: 0 }} />
            <span style={{ width: `${share(s.highRisk)}%`, background: "var(--high)", borderRadius: 0 }} />
          </div>
          <div className="row-wrap t-sm">
            <span className="badge risk-low"><span className="risk-shape" aria-hidden="true" />Faible · {s.lowRisk} ({share(s.lowRisk)} %)</span>
            <span className="badge risk-medium"><span className="risk-shape" aria-hidden="true" />Modéré · {s.mediumRisk} ({share(s.mediumRisk)} %)</span>
            <span className="badge risk-high"><span className="risk-shape" aria-hidden="true" />Élevé · {s.highRisk} ({share(s.highRisk)} %)</span>
            <span className="badge badge-neutral">Aperçu · {s.previewAssessments} (non comptées)</span>
          </div>
        </section>
      )}

      <section className="col gap-16">
        <div className="row-wrap between">
          <h2 className="t-h2">Liste des utilisateurs</h2>
          <div className="row-wrap">
            <div className="input-wrap" style={{ minWidth: 240 }}>
              <input className="input" placeholder="Rechercher (nom, e-mail)" aria-label="Rechercher" value={filters.search} onChange={(e) => update({ search: e.target.value })} style={{ paddingRight: 44 }} />
              <Search size={18} className="suffix" aria-hidden="true" />
            </div>
            <select className="select" aria-label="Filtrer par rôle" style={{ width: "auto" }} value={filters.role} onChange={(e) => update({ role: e.target.value as Role | "" })}>
              <option value="">Tous les rôles</option>
              <option value="USER">Utilisateur</option>
              <option value="ADMIN">Admin</option>
            </select>
            <select className="select" aria-label="Filtrer par statut" style={{ width: "auto" }} value={filters.status} onChange={(e) => update({ status: e.target.value as Filters["status"] })}>
              <option value="">Tous les statuts</option>
              <option value="active">Actifs</option>
              <option value="disabled">Désactivés</option>
            </select>
          </div>
        </div>

        {!users ? (
          <Skeleton height={240} />
        ) : users.content.length === 0 ? (
          <section className="card">
            <EmptyState icon={<Users size={28} />} title="Aucun utilisateur trouvé" text="Modifiez la recherche ou les filtres." />
          </section>
        ) : (
          <>
            <div className="table-box">
              <table className="table">
                <thead>
                  <tr>
                    <th scope="col">Utilisateur</th>
                    <th scope="col">Rôle</th>
                    <th scope="col">Statut</th>
                    <th scope="col" className="num">Évaluations</th>
                    <th scope="col">Dernière activité</th>
                    <th scope="col">Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {users.content.map((u) => (
                    <tr key={u.id}>
                      <td>
                        <div className="row gap-12">
                          <span className="avatar">{initials(u.firstName, u.lastName, u.email)}</span>
                          <span className="col">
                            <span className="strong">{fullName(u)}</span>
                            <span className="t-xs subtle">{u.email}</span>
                          </span>
                        </div>
                      </td>
                      <td>{ROLE_LABELS[u.role]}</td>
                      <td><StatusBadge enabled={u.enabled} /></td>
                      <td className="num">{u.assessmentCount}</td>
                      <td className="muted">{formatDate(u.lastAssessmentAt)}</td>
                      <td>
                        <div className="row gap-4">
                          <button type="button" className="btn btn-ghost btn-sm" onClick={() => setViewing(u)}>Voir</button>
                          {u.id !== currentUserId && (
                            <button type="button" className="btn btn-secondary btn-sm" onClick={() => run(adminApi.setStatus(u.id, !u.enabled))}>
                              {u.enabled ? "Désactiver" : "Activer"}
                            </button>
                          )}
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <div className="row between">
              <span className="t-sm muted">{users.content.length} affiché(s) sur {users.totalElements}</span>
              <div className="row gap-8">
                <button type="button" className="btn btn-secondary btn-sm" disabled={users.page === 0} onClick={() => setFilters((f) => ({ ...f, page: f.page - 1 }))}>Précédent</button>
                <button type="button" className="btn btn-secondary btn-sm" disabled={users.page + 1 >= users.totalPages} onClick={() => setFilters((f) => ({ ...f, page: f.page + 1 }))}>Suivant</button>
              </div>
            </div>
          </>
        )}
      </section>

      {viewing && (
        <Dialog title={fullName(viewing)} onClose={() => setViewing(null)}>
          <div className="row gap-12">
            <span className="avatar avatar-lg">{initials(viewing.firstName, viewing.lastName, viewing.email)}</span>
            <span className="muted" style={{ wordBreak: "break-all" }}>{viewing.email}</span>
          </div>
          <dl className="grid-2" style={{ margin: 0, gap: 12 }}>
            <Info label="Statut"><StatusBadge enabled={viewing.enabled} /></Info>
            <Info label="Ville">{viewing.city ?? "—"}</Info>
            <Info label="Profil complété">{viewing.profileCompletion} %</Info>
            <Info label="Évaluations">{viewing.assessmentCount}</Info>
            <Info label="Inscription">{formatMonth(viewing.createdAt)}</Info>
            <Info label="Rôle">
              {viewing.id === currentUserId ? ROLE_LABELS[viewing.role] : (
                <select className="select" aria-label="Rôle" value={viewing.role} onChange={(e) => run(adminApi.setRole(viewing.id, e.target.value as Role))}>
                  <option value="USER">Utilisateur</option>
                  <option value="ADMIN">Admin</option>
                </select>
              )}
            </Info>
          </dl>
          <div className="row" style={{ justifyContent: "flex-end" }}>
            <button type="button" className="btn btn-secondary" onClick={() => setViewing(null)}>Fermer</button>
            {viewing.id !== currentUserId && (
              <button type="button" className={viewing.enabled ? "btn btn-danger-outline" : "btn btn-primary"} onClick={() => run(adminApi.setStatus(viewing.id, !viewing.enabled))}>
                {viewing.enabled ? "Désactiver" : "Activer"}
              </button>
            )}
          </div>
        </Dialog>
      )}
    </>
  );
}

const fullName = (u: AdminUser) => [u.firstName, u.lastName].filter(Boolean).join(" ") || u.email;

function StatusBadge({ enabled }: { enabled: boolean }) {
  return enabled ? <span className="badge risk-low">Actif</span> : <span className="badge badge-neutral">Désactivé</span>;
}

function Info({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <div className="col gap-4">
      <dt className="t-label">{label}</dt>
      <dd style={{ margin: 0 }}>{children}</dd>
    </div>
  );
}
