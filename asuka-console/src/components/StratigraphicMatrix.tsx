import { useEffect, useMemo, useRef, useState } from 'react';
import ELK, { type ElkExtendedEdge, type ElkNode } from 'elkjs/lib/elk.bundled.js';
import { select } from 'd3-selection';
import { zoom, zoomIdentity, type ZoomBehavior } from 'd3-zoom';
import { AlertTriangle, GitBranch, Maximize2, ZoomIn, ZoomOut } from 'lucide-react';
import type { ExcavationWorkspace } from '../api/types';
import type { MatrixEdgeData, MatrixNodeData } from './graphs';
import { buildMatrixModel, collectStratigraphicCone } from './matrixLayout';
import { usePreferences } from '../preferences';

interface PositionedNode extends MatrixNodeData {
  x: number;
  y: number;
  width: number;
  height: number;
}

interface PositionedEdge extends MatrixEdgeData {
  path: string;
  midX: number;
  midY: number;
}

const NODE_W = 196;
const NODE_H = 56;

function buildPath(edge: ElkExtendedEdge): { path: string; midX: number; midY: number } {
  const section = edge.sections?.[0];
  if (!section) return { path: '', midX: 0, midY: 0 };
  const pts = [section.startPoint, ...(section.bendPoints ?? []), section.endPoint];
  const d = pts.map((p, i) => `${i === 0 ? 'M' : 'L'} ${p.x.toFixed(1)} ${p.y.toFixed(1)}`).join(' ');
  const mid = pts[Math.floor(pts.length / 2)];
  return { path: d, midX: mid.x, midY: mid.y };
}

export default function StratigraphicMatrix({
  workspace,
  selectedContextId,
  onSelectContext,
}: {
  workspace: ExcavationWorkspace;
  selectedContextId: string;
  onSelectContext: (contextId: string) => void;
}) {
  const { preferences } = usePreferences();
  const svgRef = useRef<SVGSVGElement | null>(null);
  const gRef = useRef<SVGGElement | null>(null);
  const zoomRef = useRef<ZoomBehavior<SVGSVGElement, unknown> | null>(null);

  const [showTransitive, setShowTransitive] = useState<boolean>(preferences.defaultMatrixMode === 'raw');
  const [spotlightOverride, setSpotlightOverride] = useState<boolean | null>(null);
  const [zoomScale, setZoomScale] = useState<number>(1);
  const [layout, setLayout] = useState<{ nodes: PositionedNode[]; edges: PositionedEdge[] }>({
    nodes: [],
    edges: [],
  });

  const hasConflict = Boolean(workspace.latestAnalysis.conflictSet);
  const conflictSpotlight = spotlightOverride ?? hasConflict;

  const model = useMemo(
    () => buildMatrixModel(workspace, preferences.dateNotation),
    [workspace, preferences.dateNotation],
  );

  const activeEdges = useMemo(
    () => (showTransitive ? model.edges : model.edges.filter((e) => !e.transitive)),
    [model.edges, showTransitive],
  );

  useEffect(() => {
    if (model.nodes.length === 0) {
      setLayout({ nodes: [], edges: [] });
      return;
    }
    let cancelled = false;
    const elk = new ELK();
    const graph: ElkNode = {
      id: 'root',
      layoutOptions: {
        'elk.algorithm': 'layered',
        'elk.direction': 'DOWN',
        'elk.edgeRouting': 'ORTHOGONAL',
        'elk.spacing.nodeNode': '46',
        'elk.layered.spacing.nodeNodeBetweenLayers': '54',
        'elk.padding': '[top=36,left=48,bottom=36,right=48]',
      },
      children: model.nodes.map((n) => ({ id: n.id, width: NODE_W, height: NODE_H })),
      edges: activeEdges.map((e) => ({ id: e.id, sources: [e.from], targets: [e.to] })),
    };

    void elk.layout(graph).then((res) => {
      if (cancelled) return;
      const nodeById = new Map(model.nodes.map((n) => [n.id, n]));
      const edgeById = new Map(activeEdges.map((e) => [e.id, e]));

      const positionedNodes: PositionedNode[] = (res.children ?? [])
        .filter((c) => nodeById.has(c.id))
        .map((c) => ({
          ...nodeById.get(c.id)!,
          x: c.x ?? 0,
          y: c.y ?? 0,
          width: c.width ?? NODE_W,
          height: c.height ?? NODE_H,
        }));

      const positionedEdges: PositionedEdge[] = (res.edges ?? [])
        .filter((e) => edgeById.has(e.id))
        .map((e) => {
          const { path, midX, midY } = buildPath(e);
          return { ...edgeById.get(e.id)!, path, midX, midY };
        });

      setLayout({ nodes: positionedNodes, edges: positionedEdges });
    });

    return () => {
      cancelled = true;
    };
  }, [model.nodes, activeEdges]);

  useEffect(() => {
    const svgEl = svgRef.current;
    const gEl = gRef.current;
    if (!svgEl || !gEl) return;

    const behavior = zoom<SVGSVGElement, unknown>()
      .scaleExtent([0.4, 2.4])
      .on('zoom', (event) => {
        select(gEl).attr('transform', event.transform.toString());
        setZoomScale(event.transform.k);
      });

    zoomRef.current = behavior;
    select(svgEl).call(behavior);
    select(svgEl).call(behavior.transform, zoomIdentity.translate(48, 24).scale(0.95));

    return () => {
      select(svgEl).on('.zoom', null);
    };
  }, [model.nodes.length]);

  const stepZoom = (factor: number) => {
    const svgEl = svgRef.current;
    const behavior = zoomRef.current;
    if (!svgEl || !behavior) return;
    select(svgEl).call(behavior.scaleBy, factor);
  };

  const resetZoom = () => {
    const svgEl = svgRef.current;
    const behavior = zoomRef.current;
    if (!svgEl || !behavior) return;
    select(svgEl).call(behavior.transform, zoomIdentity.translate(48, 24).scale(0.95));
  };

  const ancestors = useMemo(
    () => collectStratigraphicCone(selectedContextId, model.edges, 'up'),
    [selectedContextId, model.edges],
  );
  const descendants = useMemo(
    () => collectStratigraphicCone(selectedContextId, model.edges, 'down'),
    [selectedContextId, model.edges],
  );

  if (workspace.contexts.length === 0) {
    return (
      <div className="ak-stage-fill ak-center">
        <div className="ak-empty-stage">
          <div className="ak-section-title">No stratigraphic contexts recorded yet</div>
          <p className="ak-muted">
            Add your first context using the toolbar above to begin building the site matrix.
          </p>
        </div>
      </div>
    );
  }

  return (
    <div className="ak-stage-fill">
      <div className="ak-stage-toolbar">
        <div className="ak-toolbar-group">
          <button
            type="button"
            className={!showTransitive ? 'ak-btn ak-btn-signal' : 'ak-btn'}
            onClick={() => setShowTransitive(false)}
          >
            <GitBranch size={12} />
            Simplified
          </button>
          <button
            type="button"
            className={showTransitive ? 'ak-btn ak-btn-signal' : 'ak-btn'}
            onClick={() => setShowTransitive(true)}
          >
            All relations
          </button>
          {hasConflict && (
            <button
              type="button"
              className={conflictSpotlight ? 'ak-btn ak-btn-conflict' : 'ak-btn'}
              onClick={() => setSpotlightOverride(!conflictSpotlight)}
            >
              <AlertTriangle size={12} />
              {conflictSpotlight ? 'Highlighting conflict' : 'Highlight conflict'}
            </button>
          )}
        </div>

        <div className="ak-toolbar-group">
          <span className="mono ak-muted-sm">{Math.round(zoomScale * 100)}%</span>
          <button type="button" className="ak-btn" onClick={() => stepZoom(1.22)} aria-label="Zoom in">
            <ZoomIn size={13} />
          </button>
          <button type="button" className="ak-btn" onClick={() => stepZoom(0.82)} aria-label="Zoom out">
            <ZoomOut size={13} />
          </button>
          <button type="button" className="ak-btn" onClick={resetZoom} aria-label="Reset view">
            <Maximize2 size={13} />
          </button>
        </div>
      </div>

      <div className="ak-matrix-canvas-wrap">
        <svg ref={svgRef} className="ak-matrix-svg" role="img" aria-label="Stratigraphic Harris Matrix">
          <defs>
            <pattern id="ak-hatch" width="6" height="6" patternTransform="rotate(45 0 0)" patternUnits="userSpaceOnUse">
              <line x1="0" y1="0" x2="0" y2="6" stroke="#5BB561" strokeWidth="1.5" strokeOpacity="0.45" />
            </pattern>
            <filter id="ak-bloom-red" x="-40%" y="-40%" width="180%" height="180%">
              <feGaussianBlur stdDeviation="4.5" result="blur" />
              <feMerge>
                <feMergeNode in="blur" />
                <feMergeNode in="SourceGraphic" />
              </feMerge>
            </filter>
            <marker id="ak-arrow" viewBox="0 0 10 10" refX="8" refY="5" markerWidth="6" markerHeight="6" orient="auto">
              <path d="M 0 1 L 10 5 L 0 9 z" fill="#5bb561" />
            </marker>
            <marker id="ak-arrow-red" viewBox="0 0 10 10" refX="8" refY="5" markerWidth="6" markerHeight="6" orient="auto">
              <path d="M 0 1 L 10 5 L 0 9 z" fill="#d94436" />
            </marker>
          </defs>

          <g ref={gRef}>
            {layout.edges.map((edge) => {
              const isConflictEdge = conflictSpotlight && edge.conflict;
              const dimmed = conflictSpotlight && !edge.conflict;
              return (
                <g key={edge.id} opacity={dimmed ? 0.16 : 1} filter={isConflictEdge ? 'url(#ak-bloom-red)' : undefined}>
                  <path
                    d={edge.path}
                    fill="none"
                    stroke={isConflictEdge ? '#d94436' : edge.transitive ? '#2b4f7a' : '#5bb561'}
                    strokeWidth={isConflictEdge ? 2.4 : edge.transitive ? 1 : 1.5}
                    strokeDasharray={edge.transitive ? '4 4' : undefined}
                    markerEnd={isConflictEdge ? 'url(#ak-arrow-red)' : 'url(#ak-arrow)'}
                  />
                </g>
              );
            })}

            {layout.nodes.map((node) => {
              const isSelected = node.id === selectedContextId;
              const isAncestor = ancestors.has(node.id);
              const isDescendant = descendants.has(node.id);
              const isConflictNode = conflictSpotlight && node.conflict;
              const dimmed = conflictSpotlight && !node.conflict && !isSelected;

              const stroke = isSelected
                ? '#ddf13e'
                : isConflictNode
                  ? '#d94436'
                  : isAncestor || isDescendant
                    ? '#5bb561'
                    : '#1c3a5e';

              return (
                <g
                  key={node.id}
                  transform={`translate(${node.x}, ${node.y})`}
                  opacity={dimmed ? 0.25 : 1}
                  onClick={() => onSelectContext(node.id)}
                  style={{ cursor: 'pointer' }}
                >
                  <rect
                    width={node.width}
                    height={node.height}
                    rx={0}
                    fill={node.hull ? 'url(#ak-hatch)' : '#081b33'}
                    stroke={stroke}
                    strokeWidth={isSelected || isConflictNode ? 2 : 1.2}
                  />
                  <rect
                    width={node.width}
                    height={node.height}
                    rx={0}
                    fill="#081b33"
                    fillOpacity={node.hull ? 0.72 : 0}
                  />
                  <text x={12} y={22} fill={isSelected ? '#ddf13e' : '#f5f5f0'} fontSize="13" className="mono">
                    {node.code}
                  </text>
                  <text x={node.width - 12} y={22} textAnchor="end" fill="#7690ad" fontSize="10" className="mono">
                    {node.trench}
                  </text>
                  <text x={12} y={42} fill="#a8bdd6" fontSize="11" className="mono">
                    {node.windowText}
                  </text>
                </g>
              );
            })}
          </g>
        </svg>
      </div>
    </div>
  );
}
