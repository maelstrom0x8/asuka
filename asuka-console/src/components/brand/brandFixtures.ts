import type {
  BranchSpec,
  EntailmentPair,
  MatrixEdgeData,
  MatrixNodeData,
  RelateEdge,
  RelateNodeInput,
  SampleCurve,
} from '../graphs';
import type { TeardownChapter } from '../three';

export const BRAND_MATRIX_NODES: readonly MatrixNodeData[] = [
  { id: 'ctx-105', code: 'C-105', trench: 'T1', label: 'Levelling rubble', windowText: '[1155, +inf]', hull: false, conflict: false },
  { id: 'ctx-104', code: 'C-104', trench: 'T1', label: 'Destruction charcoal', windowText: '[1155, 1225]', hull: true, conflict: true },
  { id: 'ctx-103', code: 'C-103', trench: 'T1', label: 'Occupation floor · F-04', windowText: '[1030, 1225]', hull: false, conflict: true },
  { id: 'ctx-102', code: 'C-102', trench: 'T1', label: 'Foundation wall', windowText: '[1030, 1225]', hull: false, conflict: false },
  { id: 'ctx-101', code: 'C-101', trench: 'T1', label: 'Basal hearth clay', windowText: '[1030, 1155]', hull: true, conflict: false },
  { id: 'ctx-203', code: 'C-203', trench: 'T2', label: 'Cobbled yard seal', windowText: '[1080, +inf]', hull: false, conflict: false },
  { id: 'ctx-202', code: 'C-202', trench: 'T2', label: 'Primary fill · S-09', windowText: '[1080, 1140]', hull: true, conflict: false },
  { id: 'ctx-201', code: 'C-201', trench: 'T2', label: 'Boundary ditch cut', windowText: '[-inf, 1140]', hull: false, conflict: false },
];

export const BRAND_MATRIX_EDGES: readonly MatrixEdgeData[] = [
  { id: 'e1', from: 'ctx-105', to: 'ctx-104', label: 'ABOVE', transitive: false, conflict: false },
  { id: 'e2', from: 'ctx-104', to: 'ctx-103', label: 'SEALS', transitive: false, conflict: true },
  { id: 'e3', from: 'ctx-103', to: 'ctx-102', label: 'ABOVE', transitive: false, conflict: false },
  { id: 'e4', from: 'ctx-102', to: 'ctx-101', label: 'ABOVE', transitive: false, conflict: false },
  { id: 'e5', from: 'ctx-203', to: 'ctx-202', label: 'SEALS', transitive: false, conflict: false },
  { id: 'e6', from: 'ctx-202', to: 'ctx-201', label: 'FILLS', transitive: false, conflict: false },
  { id: 'e7', from: 'ctx-104', to: 'ctx-202', label: 'THEORY A', transitive: false, conflict: false },
  { id: 'e8', from: 'ctx-105', to: 'ctx-103', label: 'TRANSITIVE', transitive: true, conflict: false },
  { id: 'e9', from: 'ctx-104', to: 'ctx-101', label: 'TRANSITIVE', transitive: true, conflict: false },
  { id: 'e10', from: 'ctx-203', to: 'ctx-201', label: 'TRANSITIVE', transitive: true, conflict: false },
];

export const BRAND_FORCE_NODES: readonly RelateNodeInput[] = [
  { id: 'exc', label: 'Alder Ridge', type: 'Excavation', group: 'EVIDENCE' },
  { id: 'c103', label: 'C-103', type: 'Context', group: 'EVIDENCE' },
  { id: 'c104', label: 'C-104', type: 'Context', group: 'EVIDENCE' },
  { id: 'c202', label: 'C-202', type: 'Context', group: 'EVIDENCE' },
  { id: 'note02', label: 'note-02 (Bioturb.)', type: 'FieldNote', group: 'EVIDENCE' },
  { id: 'note03', label: 'note-03 (Seal)', type: 'FieldNote', group: 'EVIDENCE' },
  { id: 'find04', label: 'F-04 Coin', type: 'Find', group: 'EVIDENCE' },
  { id: 'find09', label: 'S-09 Grain', type: 'Find', group: 'EVIDENCE' },
  { id: 'smp04', label: 'smp-04 TPQ', type: 'DatedSample', group: 'EVIDENCE' },
  { id: 'smp05', label: 'OxA-41205', type: 'DatedSample', group: 'EVIDENCE' },
  { id: 'rel03', label: 'rel-03 SEALS', type: 'RelationClaim', group: 'CLAIM' },
  { id: 'assoc04', label: 'assoc-04 TPQ', type: 'AssociationClaim', group: 'CLAIM' },
  { id: 'assoc05', label: 'assoc-05 SEAL', type: 'AssociationClaim', group: 'CLAIM' },
  { id: 'cs1', label: 'ConflictSet #1', type: 'ConflictSet', group: 'INTERPRETIVE' },
  { id: 'run2', label: 'RUN-02', type: 'AnalysisRun', group: 'INTERPRETIVE' },
  { id: 'theoryA', label: 'Theory A', type: 'Interpretation', group: 'INTERPRETIVE' },
  { id: 'theoryB', label: 'Theory B', type: 'Interpretation', group: 'INTERPRETIVE' },
];

export const BRAND_FORCE_EDGES: readonly RelateEdge[] = [
  { source: 'exc', target: 'c103', rel: 'HAS_CONTEXT' },
  { source: 'exc', target: 'c104', rel: 'HAS_CONTEXT' },
  { source: 'exc', target: 'c202', rel: 'HAS_CONTEXT' },
  { source: 'c103', target: 'note02', rel: 'HAS_NOTE' },
  { source: 'c104', target: 'note03', rel: 'HAS_NOTE' },
  { source: 'c103', target: 'find04', rel: 'CONTAINS_FIND' },
  { source: 'c202', target: 'find09', rel: 'CONTAINS_FIND' },
  { source: 'find04', target: 'smp04', rel: 'HAS_SAMPLE' },
  { source: 'smp04', target: 'assoc04', rel: 'HAS_ASSOCIATION' },
  { source: 'assoc04', target: 'c103', rel: 'CONSTRAINS' },
  { source: 'smp05', target: 'assoc05', rel: 'HAS_ASSOCIATION' },
  { source: 'assoc05', target: 'c104', rel: 'CONSTRAINS' },
  { source: 'rel03', target: 'c104', rel: 'FROM_CONTEXT' },
  { source: 'rel03', target: 'c103', rel: 'TO_CONTEXT' },
  { source: 'cs1', target: 'rel03', rel: 'INVOLVES' },
  { source: 'cs1', target: 'assoc04', rel: 'INVOLVES' },
  { source: 'cs1', target: 'assoc05', rel: 'INVOLVES' },
  { source: 'run2', target: 'cs1', rel: 'FOUND_CONFLICT' },
  { source: 'run2', target: 'theoryA', rel: 'EVALUATED' },
  { source: 'run2', target: 'theoryB', rel: 'EVALUATED' },
];

export const BRAND_RADIOCARBON_SAMPLES: readonly SampleCurve[] = [
  {
    id: 'oxa-41201',
    label: 'OxA-41201 · C-101 Hearth (945 +/- 22 BP)',
    color: '#1f5696',
    hull: [1030, 1155],
    peaks: [
      { center: 1062, sigma: 18, weight: 0.55 },
      { center: 1122, sigma: 16, weight: 0.72 },
    ],
  },
  {
    id: 'smp-09',
    label: 'Sample S-09 · C-202 Ditch Fill (Bimodal AMS)',
    color: '#5bb561',
    hull: [1080, 1140],
    peaks: [
      { center: 1098, sigma: 11, weight: 0.85 },
      { center: 1126, sigma: 10, weight: 0.62 },
    ],
  },
  {
    id: 'oxa-41205',
    label: 'OxA-41205 · C-104 Destruction Seal (860 +/- 20 BP)',
    color: '#ddf13e',
    hull: [1155, 1225],
    peaks: [{ center: 1192, sigma: 18, weight: 0.92 }],
  },
];

export const BRAND_DECISION_BRANCHES: readonly BranchSpec[] = [
  {
    id: 'early',
    range: '[-inf, 1154]',
    surviving: ['Theory A'],
    eliminated: ['Theory B'],
    windowRange: [1080, 1140],
    bars: [
      { col: 0, code: 'C-101', start: 1030, end: 1155, color: '#1f5696' },
      { col: 0, code: 'C-104', start: 1155, end: 1225, color: '#5bb561' },
      { col: 1, code: 'C-202 (S-09)', start: 1080, end: 1140, color: '#ddf13e' },
      { col: 1, code: 'C-203', start: 1140, end: 1290, color: '#0d7a5f' },
    ],
  },
  {
    id: 'overlap',
    range: '[1155, 1225]',
    surviving: ['Theory A', 'Theory B'],
    eliminated: [],
    windowRange: [1155, 1225],
    bars: [
      { col: 0, code: 'C-101', start: 1030, end: 1155, color: '#1f5696' },
      { col: 0, code: 'C-104', start: 1155, end: 1225, color: '#5bb561' },
      { col: 1, code: 'C-202 (S-09)', start: 1155, end: 1225, color: '#ddf13e' },
      { col: 1, code: 'C-203', start: 1225, end: 1290, color: '#0d7a5f' },
    ],
  },
  {
    id: 'late',
    range: '[1226, +inf]',
    surviving: ['Theory B'],
    eliminated: ['Theory A'],
    windowRange: [1230, 1280],
    bars: [
      { col: 0, code: 'C-101', start: 1030, end: 1155, color: '#1f5696' },
      { col: 0, code: 'C-104', start: 1155, end: 1225, color: '#5bb561' },
      { col: 1, code: 'C-202 (S-09)', start: 1230, end: 1280, color: '#ddf13e' },
      { col: 1, code: 'C-203', start: 1280, end: 1290, color: '#0d7a5f' },
    ],
  },
];

export const BRAND_RING_CONTEXTS: readonly string[] = [
  'C-101',
  'C-102',
  'C-103',
  'C-104',
  'C-105',
  'C-201',
  'C-202',
  'C-203',
];

export const BRAND_ENTAILED_PAIRS: readonly EntailmentPair[] = [
  ['C-101', 'C-102'],
  ['C-101', 'C-103'],
  ['C-101', 'C-104'],
  ['C-101', 'C-105'],
  ['C-102', 'C-103'],
  ['C-102', 'C-104'],
  ['C-102', 'C-105'],
  ['C-103', 'C-104'],
  ['C-103', 'C-105'],
  ['C-104', 'C-105'],
  ['C-201', 'C-202'],
  ['C-201', 'C-203'],
  ['C-202', 'C-203'],
  ['C-202', 'C-104'],
  ['C-201', 'C-104'],
];

export const BRAND_TEARDOWN_CHAPTERS: readonly TeardownChapter[] = [
  {
    step: '01',
    title: 'Sealed Excavation Core',
    detail: 'Scroll down to explode the stratigraphic assembly. All layers start locked in their baseline spatial alignment.',
    range: [0, 0.25],
  },
  {
    step: '02',
    title: 'Outer Surface & Destruction Seal',
    detail: 'Upper levelling rubble (C-105) and destruction horizon (C-104) lift away, exposing the occupation floor and coin F-04.',
    range: [0.25, 0.55],
  },
  {
    step: '03',
    title: 'Internal Constraint Conduits',
    detail: 'With strata separated along Y, stratigraphic precedence arcs and the STN kernel become directly inspectable.',
    range: [0.55, 0.8],
  },
  {
    step: '04',
    title: 'Full Exploded Teardown',
    detail: 'Maximum separation reveals basal hearth C-101, boundary ditch C-201/C-202, and the glowing Relate graph core.',
    range: [0.8, 1.01],
  },
];
