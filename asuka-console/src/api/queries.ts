import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  addExcavationContext,
  addExcavationFieldNote,
  addExcavationRelation,
  addSampleDate,
  askInvestigativeAgent,
  createExcavation,
  evaluateCounterfactual,
  getConflictNotes,
  getContextEvidenceChain,
  getExcavationWorkspace,
  getRunDiff,
  importHmdpZip,
  importPhaserJson,
  listExcavations,
  listRunHistory,
  runInspectorCypher,
  updateAssociationClaim,
  updateRelationClaim,
} from './client';
import type { AddSampleDatePayload, AssociationRole, ClaimStatus, RelationType } from './types';

export function useExcavations() {
  return useQuery({
    queryKey: ['excavations'],
    queryFn: listExcavations,
  });
}

export function useCreateExcavation() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (payload: { name: string; siteCode?: string; license?: string }) => createExcavation(payload),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['excavations'] });
    },
  });
}

export function useAddContext(excavationId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (payload: { code: string; trench: string; contextType: string; description: string }) =>
      addExcavationContext(excavationId, payload),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['workspace', excavationId] });
      void qc.invalidateQueries({ queryKey: ['runs', excavationId] });
    },
  });
}

export function useAddRelation(excavationId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (payload: {
      fromContextId: string;
      toContextId: string;
      relationType: RelationType;
      noteId?: string;
      sourceQuote?: string;
      recordedBy?: string;
    }) => addExcavationRelation(excavationId, payload),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['workspace', excavationId] });
      void qc.invalidateQueries({ queryKey: ['runs', excavationId] });
    },
  });
}

export function useAddFieldNote(excavationId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (payload: { contextId: string; author: string; text: string }) =>
      addExcavationFieldNote(excavationId, payload),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['workspace', excavationId] });
    },
  });
}

export function useWorkspace(excavationId: string | undefined) {
  return useQuery({
    queryKey: ['workspace', excavationId],
    queryFn: () => getExcavationWorkspace(excavationId!),
    enabled: Boolean(excavationId),
  });
}

export function useRunHistory(excavationId: string | undefined) {
  return useQuery({
    queryKey: ['runs', excavationId],
    queryFn: () => listRunHistory(excavationId!),
    enabled: Boolean(excavationId),
  });
}

export function useRunDiff(runId: string | undefined) {
  return useQuery({
    queryKey: ['run-diff', runId],
    queryFn: () => getRunDiff(runId!),
    enabled: Boolean(runId),
  });
}

export function useConflictNotes(conflictSetId: string | null | undefined) {
  return useQuery({
    queryKey: ['conflict-notes', conflictSetId],
    queryFn: () => getConflictNotes(conflictSetId!),
    enabled: Boolean(conflictSetId),
  });
}

export function useUpdateRelationClaim(excavationId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ claimId, status }: { claimId: string; status: ClaimStatus }) =>
      updateRelationClaim(claimId, status),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['workspace', excavationId] });
      void qc.invalidateQueries({ queryKey: ['runs', excavationId] });
    },
  });
}

export function useUpdateAssociationClaim(excavationId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({
      claimId,
      status,
      associationRole,
    }: {
      claimId: string;
      status: ClaimStatus;
      associationRole: AssociationRole;
    }) => updateAssociationClaim(claimId, status, associationRole),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['workspace', excavationId] });
      void qc.invalidateQueries({ queryKey: ['runs', excavationId] });
    },
  });
}

export function useAddSampleDate(excavationId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ findId, payload }: { findId: string; payload: AddSampleDatePayload }) =>
      addSampleDate(findId, payload),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['workspace', excavationId] });
      void qc.invalidateQueries({ queryKey: ['runs', excavationId] });
    },
  });
}

export function useCounterfactual(excavationId: string) {
  return useMutation({
    mutationFn: ({
      claimId,
      newStatus,
      newRole,
    }: {
      claimId: string;
      newStatus: ClaimStatus;
      newRole?: AssociationRole;
    }) => evaluateCounterfactual(excavationId, claimId, newStatus, newRole),
  });
}

export function useInspectorCypher() {
  return useMutation({
    mutationFn: ({ cypher, limit }: { cypher: string; limit: number }) => runInspectorCypher(cypher, limit),
  });
}

export function useImportPhaser() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (rawJson: string) => importPhaserJson(rawJson),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['excavations'] });
    },
  });
}

export function useImportHmdp() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (file: File) => importHmdpZip(file),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['excavations'] });
    },
  });
}

export function useAskAgent(excavationId: string) {
  return useMutation({
    mutationFn: (question: string) => askInvestigativeAgent(excavationId, question),
  });
}

export function useContextEvidenceChain(excavationId: string, contextId: string | undefined) {
  return useQuery({
    queryKey: ['context-trace', excavationId, contextId],
    queryFn: () => getContextEvidenceChain(excavationId, contextId ?? ''),
    enabled: Boolean(excavationId && contextId),
  });
}

