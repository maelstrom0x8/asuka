import { useState } from 'react';
import { AlertTriangle, CheckCircle2, FileText, RotateCcw } from 'lucide-react';
import type { AssociationRole, ExcavationWorkspace } from '../api/types';
import {
  useConflictNotes,
  useUpdateAssociationClaim,
  useUpdateRelationClaim,
} from '../api/queries';
import {
  formatAssociationRole,
  formatConflictKind,
  formatConflictMinimality,
  formatRelationType,
} from './domainLabels';

const RESTORABLE_ROLES: readonly AssociationRole[] = [
  'PRIMARY_DEPOSITION',
  'CONSTRUCTION_MATERIAL',
  'USE_PHASE_DEPOSIT',
  'SEALING_HORIZON',
];

export default function ConflictSpotlight({ workspace }: { workspace: ExcavationWorkspace }) {
  const conflict = workspace.latestAnalysis.conflictSet;
  const { data: notes } = useConflictNotes(conflict?.id);
  const updateRelation = useUpdateRelationClaim(workspace.excavation.id);
  const updateAssociation = useUpdateAssociationClaim(workspace.excavation.id);
  const [selectedRestoreRoles, setSelectedRestoreRoles] = useState<Record<string, AssociationRole>>({});

  if (!conflict) {
    return (
      <div className="ak-inspector-section ak-inspector-consistent">
        <div className="ak-panel-head">
          <span className="ak-subtle-label">Chronology status</span>
          <span className="ak-status-ok">
            <CheckCircle2 size={13} />
            Consistent
          </span>
        </div>
        <p className="ak-muted">
          All accepted stratigraphic relations and dated finds agree without contradiction.
        </p>
      </div>
    );
  }

  const involvedIds = new Set(conflict.involvedClaims.map((c) => c.sourceNodeId));
  const involvedAssociations = workspace.associationClaims.filter((a) => involvedIds.has(a.id));
  const involvedRelations = workspace.relationClaims.filter((r) => involvedIds.has(r.id));
  const contextCode = (ctxId: string) => workspace.contexts.find((c) => c.id === ctxId)?.code ?? ctxId;

  return (
    <div className="ak-inspector-section ak-inspector-conflict">
      <div className="ak-panel-head">
        <span className="ak-status-bad">
          <AlertTriangle size={13} />
          {formatConflictKind(conflict.kind)}
        </span>
        <span className="ak-muted-sm">{formatConflictMinimality(conflict.minimality)}</span>
      </div>

      <p className="ak-conflict-summary">{conflict.summary}</p>

      <div className="ak-claim-actions">
        {involvedAssociations.map((assoc) => {
          const isDetached =
            assoc.associationRole === 'SUSPECTED_INTRUSIVE' ||
            assoc.associationRole === 'SUSPECTED_RESIDUAL';
          const priorRole = assoc.previousActiveRole ?? null;
          const explicitRole = selectedRestoreRoles[assoc.id] ?? '';
          const restoreRole = priorRole ?? (explicitRole || null);
          return (
            <div key={assoc.id} className="ak-claim-row">
              <div>
                <div className="ak-claim-title">
                  Context {contextCode(assoc.contextId)} · {formatAssociationRole(assoc.associationRole)}
                </div>
                {assoc.sourceQuote && <div className="ak-muted-sm">"{assoc.sourceQuote}"</div>}
              </div>
              <div className="ak-toolbar-group">
                {isDetached && !priorRole && (
                  <select
                    aria-label={`Select restore role for ${assoc.id}`}
                    value={explicitRole}
                    onChange={(e) =>
                      setSelectedRestoreRoles((prev) => ({
                        ...prev,
                        [assoc.id]: e.target.value as AssociationRole,
                      }))
                    }
                  >
                    <option value="">Choose role</option>
                    {RESTORABLE_ROLES.map((r) => (
                      <option key={r} value={r}>
                        {formatAssociationRole(r)}
                      </option>
                    ))}
                  </select>
                )}
                <button
                  type="button"
                  className="ak-btn ak-btn-signal"
                  disabled={updateAssociation.isPending || (isDetached && !restoreRole)}
                  onClick={() => {
                    const targetRole: AssociationRole = isDetached
                      ? (restoreRole as AssociationRole)
                      : 'SUSPECTED_INTRUSIVE';
                    updateAssociation.mutate({
                      claimId: assoc.id,
                      status: 'ACCEPTED',
                      associationRole: targetRole,
                    });
                  }}
                >
                  <RotateCcw size={12} />
                  {isDetached
                    ? priorRole
                      ? `Restore (${formatAssociationRole(priorRole)})`
                      : 'Restore role'
                    : 'Mark intrusive'}
                </button>
              </div>
            </div>
          );
        })}

        {involvedRelations.map((rel) => (
          <div key={rel.id} className="ak-claim-row">
            <div>
              <div className="ak-claim-title">
                Context {contextCode(rel.fromContextId)} {formatRelationType(rel.relationType).toLowerCase()} Context{' '}
                {contextCode(rel.toContextId)}
              </div>
            </div>
            <button
              type="button"
              className="ak-btn"
              disabled={updateRelation.isPending}
              onClick={() =>
                updateRelation.mutate({
                  claimId: rel.id,
                  status: rel.status === 'ACCEPTED' ? 'DISPUTED' : 'ACCEPTED',
                })
              }
            >
              {rel.status === 'ACCEPTED' ? 'Mark disputed' : 'Accept'}
            </button>
          </div>
        ))}
      </div>

      {notes && notes.length > 0 && (
        <div className="ak-notes-block">
          <div className="ak-subtle-label">
            <FileText size={12} style={{ verticalAlign: 'middle', marginRight: 5 }} />
            Linked field notes
          </div>
          {notes.map((n) => (
            <blockquote key={n.noteId} className="ak-quote">
              <div className="ak-quote-head">
                Context {n.contextCode} · {n.trench}
              </div>
              <div>"{n.noteText}"</div>
            </blockquote>
          ))}
        </div>
      )}
    </div>
  );
}

