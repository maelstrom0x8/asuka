import { useEffect, useMemo, useRef, useState } from 'react';
import ELK, { type ElkExtendedEdge, type ElkNode } from 'elkjs/lib/elk.bundled.js';
import { select } from 'd3-selection';
import { zoom, zoomIdentity, type ZoomBehavior } from 'd3-zoom';
import { AlertTriangle, GitBranch, Maximize2, ZoomIn, ZoomOut } from 'lucide-react';

interface MatrixNodeData {
  id: string;
  code: string;
  trench: 'T1' | 'T2';
  label: string;
  windowText: string;
  hull: boolean;
  conflict: boolean;
}

interface MatrixEdgeData {
  id: string;
  from: string;
  to: string;
  label: string;
  transitive: boolean;
  conflict: boolean;
}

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

const NODES: readonly MatrixNodeData[] = [
  { id: 'ctx-105', code: 'C-105', trench: 'T1', label: 'Levelling rubble', windowText: '[1155, +inf]', hull: false, conflict: false },
  { id: 'ctx-104', code: 'C-104', trench: 'T1', label: 'Destruction charcoal', windowText: '[1155, 1225]', hull: true, conflict: true },
  { id: 'ctx-103', code: 'C-103', trench: 'T1', label: 'Occupation floor · F-04', windowText: '[1030, 1225]', hull: false, conflict: true },
  { id: 'ctx-102', code: 'C-102', trench: 'T1', label: 'Foundation wall', windowText: '[1030, 1225]', hull: false, conflict: false },
  { id: 'ctx-101', code: 'C-101', trench: 'T1', label: 'Basal hearth clay', windowText: '[1030, 1155]', hull: true, conflict: false },
  { id: 'ctx-203', code: 'C-203', trench: 'T2', label: 'Cobbled yard seal', windowText: '[1080, +inf]', hull: false, conflict: false },
  { id: 'ctx-202', code: 'C-202', trench: 'T2', label: 'Primary fill · S-09', windowText: '[1080, 1140]', hull: true, conflict: false },
  { id: 'ctx-201', code: 'C-201', trench: 'T2', label: 'Boundary ditch cut', windowText: '[-inf, 1140]', hull: false, conflict: false },
];

const EDGES: readonly MatrixEdgeData[] = [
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

const NODE_W = 184;
const NODE_H = 54;

function buildSvgPath(edge: ElkExtendedEdge): { path: string; midX: number; midY: number } {
  const section = edge.sections?.[0];
  if (!section) {
    return { path: '', midX: 0, midY: 0 };
  }
  const pts = [section.startPoint, ...(section.bendPoints ?? []), section.endPoint];
  const d = pts.map((p, i) => `${i === 0 ? 'M' : 'L'} ${p.x.toFixed(1)} ${p.y.toFixed(1)}`).join(' ');
  const mid = pts[Math.floor(pts.length / 2)];
  return { path: d, midX: mid.x, midY: mid.y };
}

function collectCone(startId: string, edges: readonly MatrixEdgeData[], direction: 'up' | 'down'): Set<string> {
  const visited = new Set<string>();
  const queue = [startId];
  while (queue.length > 0) {
    const curr = queue.shift();
    if (!curr) continue;
    for (const e of edges) {
      if (e.transitive) continue;
      const next = direction === 'down' ? (e.from === curr ? e.to : null) : e.to === curr ? e.from : null;
      if (next && !visited.has(next)) {
        visited.add(next);
        queue.push(next);
      }
    }
  }
  return visited;
}

export default function ElkHarrisMatrixExhibit() {
  const svgRef = useRef<SVGSVGElement | null>(null);
  const gRef = useRef<SVGGElement | null>(null);
  const zoomBehaviorRef = useRef<ZoomBehavior<SVGSVGElement, unknown> | null>(null);

  const [showTransitive, setShowTransitive] = useState<boolean>(false);
  const [conflictSpotlight, setConflictSpotlight] = useState<boolean>(false);
  const [selectedId, setSelectedId] = useState<string>('ctx-104');
  const [zoomScale, setZoomScale] = useState<number>(1);
  const [layout, setLayout] = useState<{ nodes: PositionedNode[]; edges: PositionedEdge[] }>({
    nodes: [],
    edges: [],
  });

  const activeEdges = useMemo(
    () => (showTransitive ? EDGES : EDGES.filter((e) => !e.transitive)),
    [showTransitive],
  );

  useEffect(() => {
    let cancelled = false;
    const elk = new ELK();
    const graph: ElkNode = {
      id: 'root',
      layoutOptions: {
        'elk.algorithm': 'layered',
        'elk.direction': 'DOWN',
        'elk.edgeRouting': 'ORTHOGONAL',
        'elk.spacing.nodeNode': '48',
        'elk.layered.spacing.nodeNodeBetweenLayers': '52',
        'elk.padding': '[top=36,left=48,bottom=36,right=48]',
      },
      children: NODES.map((n) => ({ id: n.id, width: NODE_W, height: NODE_H })),
      edges: activeEdges.map((e) => ({ id: e.id, sources: [e.from], targets: [e.to] })),
    };

    elk.layout(graph).then((res) => {
      if (cancelled) return;
      const nodeById = new Map(NODES.map((n) => [n.id, n]));
      const edgeById = new Map(activeEdges.map((e) => [e.id, e]));

      const positionedNodes: PositionedNode[] = (res.children ?? []).map((child) => {
        const meta = nodeById.get(child.id)!;
        return {
          ...meta,
          x: child.x ?? 0,
          y: child.y ?? 0,
          width: child.width ?? NODE_W,
          height: child.height ?? NODE_H,
        };
      });

      const positionedEdges: PositionedEdge[] = (res.edges ?? []).map((edge) => {
        const meta = edgeById.get(edge.id)!;
        const { path, midX, midY } = buildSvgPath(edge);
        return { ...meta, path, midX, midY };
      });

      setLayout({ nodes: positionedNodes, edges: positionedEdges });
    });

    return () => {
      cancelled = true;
    };
  }, [activeEdges]);

  useEffect(() => {
    const svgEl = svgRef.current;
    const gEl = gRef.current;
    if (!svgEl || !gEl) return;

    const behavior = zoom<SVGSVGElement, unknown>()
      .scaleExtent([0.45, 2.4])
      .on('zoom', (event) => {
        select(gEl).attr('transform', event.transform.toString());
        setZoomScale(event.transform.k);
      });

    zoomBehaviorRef.current = behavior;
    select(svgEl).call(behavior);
    select(svgEl).call(behavior.transform, zoomIdentity.translate(120, 20).scale(0.92));

    return () => {
      select(svgEl).on('.zoom', null);
    };
  }, []);

  const stepZoom = (factor: number) => {
    const svgEl = svgRef.current;
    const behavior = zoomBehaviorRef.current;
    if (!svgEl || !behavior) return;
    select(svgEl).call(behavior.scaleBy, factor);
  };

  const resetZoom = () => {
    const svgEl = svgRef.current;
    const behavior = zoomBehaviorRef.current;
    if (!svgEl || !behavior) return;
    select(svgEl).call(behavior.transform, zoomIdentity.translate(120, 20).scale(0.92));
  };

  const ancestors = useMemo(() => collectCone(selectedId, EDGES, 'up'), [selectedId]);
  const descendants = useMemo(() => collectCone(selectedId, EDGES, 'down'), [selectedId]);

  return (
    <div className="gx-card gx-card-dark">
      <div className="gx-toolbar">
        <div className="gx-toolbar-group">
          <button
            type="button"
            className={!showTransitive ? 'dx-btn dx-btn-canvas dx-btn-canvas-active' : 'dx-btn dx-btn-canvas'}
            onClick={() => setShowTransitive(false)}
          >
            <GitBranch size={11} style={{ verticalAlign: 'middle', marginRight: 4 }} />
            Canonical Reduced
          </button>
          <button
            type="button"
            className={showTransitive ? 'dx-btn dx-btn-canvas dx-btn-canvas-active' : 'dx-btn dx-btn-canvas'}
            onClick={() => setShowTransitive(true)}
          >
            + Transitive Edges
          </button>
          <button
            type="button"
            className={conflictSpotlight ? 'dx-btn dx-pill-conflict' : 'dx-btn dx-btn-canvas'}
            onClick={() => setConflictSpotlight((v) => !v)}
          >
            <AlertTriangle size={11} style={{ verticalAlign: 'middle', marginRight: 4 }} />
            {conflictSpotlight ? 'Conflict Spotlight: ON' : 'Conflict Spotlight'}
          </button>
        </div>

        <div className="gx-toolbar-group">
          <span className="mono" style={{ fontSize: '0.72rem', color: '#9db2cc' }}>
            ZOOM {Math.round(zoomScale * 100)}%
          </span>
          <button type="button" className="dx-btn dx-btn-canvas" onClick={() => stepZoom(1.22)} aria-label="Zoom In">
            <ZoomIn size={13} />
          </button>
          <button type="button" className="dx-btn dx-btn-canvas" onClick={() => stepZoom(0.82)} aria-label="Zoom Out">
            <ZoomOut size={13} />
          </button>
          <button type="button" className="dx-btn dx-btn-canvas" onClick={resetZoom} aria-label="Reset View">
            <Maximize2 size={13} />
          </button>
        </div>
      </div>

      <div className="gx-svg-stage">
        <svg ref={svgRef} className="gx-svg-canvas" role="img" aria-label="ELK Layered Harris Matrix">
          <defs>
            <pattern id="gx-hatch" width="6" height="6" patternTransform="rotate(45 0 0)" patternUnits="userSpaceOnUse">
              <line x1="0" y1="0" x2="0" y2="6" stroke="#5BB561" strokeWidth="1.5" strokeOpacity="0.48" />
            </pattern>
            <filter id="gx-bloom-red" x="-40%" y="-40%" width="180%" height="180%">
              <feGaussianBlur stdDeviation="4.5" result="blur" />
              <feMerge>
                <feMergeNode in="blur" />
                <feMergeNode in="SourceGraphic" />
              </feMerge>
            </filter>
            <marker id="gx-arrow" viewBox="0 0 10 10" refX="8" refY="5" markerWidth="6" markerHeight="6" orient="auto">
              <path d="M 0 1 L 10 5 L 0 9 z" fill="#5bb561" />
            </marker>
            <marker id="gx-arrow-red" viewBox="0 0 10 10" refX="8" refY="5" markerWidth="6" markerHeight="6" orient="auto">
              <path d="M 0 1 L 10 5 L 0 9 z" fill="#d94436" />
            </marker>
          </defs>

          <g ref={gRef}>
            {layout.edges.map((edge) => {
              const isConflictEdge = conflictSpotlight && edge.conflict;
              const dimmed = conflictSpotlight && !edge.conflict;
              return (
                <g key={edge.id} opacity={dimmed ? 0.16 : 1} filter={isConflictEdge ? 'url(#gx-bloom-red)' : undefined}>
                  <path
                    d={edge.path}
                    fill="none"
                    stroke={isConflictEdge ? '#d94436' : edge.transitive ? '#4b6b8f' : '#5bb561'}
                    strokeWidth={isConflictEdge ? 2.6 : edge.transitive ? 1.2 : 1.7}
                    strokeDasharray={edge.transitive ? '4 4' : undefined}
                    className={isConflictEdge ? 'mx-edge-flow' : undefined}
                    markerEnd={isConflictEdge ? 'url(#gx-arrow-red)' : 'url(#gx-arrow)'}
                  />
                  <text
                    x={edge.midX + 6}
                    y={edge.midY - 4}
                    fill={isConflictEdge ? '#e89b3c' : '#8ea6c2'}
                    fontFamily="Iosevka, monospace"
                    fontSize="9"
                  >
                    {edge.label}
                  </text>
                </g>
              );
            })}

            {layout.nodes.map((node) => {
              const isSelected = node.id === selectedId;
              const isAncestor = ancestors.has(node.id);
              const isDescendant = descendants.has(node.id);
              const isConflictNode = conflictSpotlight && node.conflict;
              const dimmed = conflictSpotlight && !node.conflict;

              const stroke = isSelected
                ? '#ddf13e'
                : isConflictNode
                  ? '#d94436'
                  : isAncestor
                    ? '#5bb561'
                    : isDescendant
                      ? '#1f5696'
                      : '#2a4c73';

              return (
                <g
                  key={node.id}
                  transform={`translate(${node.x}, ${node.y})`}
                  opacity={dimmed ? 0.2 : 1}
                  filter={isConflictNode ? 'url(#gx-bloom-red)' : undefined}
                  onClick={() => setSelectedId(node.id)}
                  style={{ cursor: 'pointer' }}
                >
                  <rect
                    width={node.width}
                    height={node.height}
                    fill={node.hull ? 'url(#gx-hatch)' : '#0e2747'}
                    stroke={stroke}
                    strokeWidth={isSelected || isConflictNode ? 2.2 : 1.2}
                  />
                  <rect width={node.width} height={node.height} fill="#0e2747" fillOpacity={node.hull ? 0.72 : 0} />
                  <rect width={4} height={node.height} fill={stroke} />
                  <text x={14} y={21} fill={isSelected ? '#ddf13e' : '#f5f5f0'} fontFamily="Titillium Web, sans-serif" fontWeight="900" fontSize="14">
                    {node.code} · {node.trench}
                  </text>
                  <text x={node.width - 10} y={21} textAnchor="end" fill="#8ea6c2" fontFamily="Iosevka, monospace" fontSize="10">
                    {node.windowText}
                  </text>
                  <text x={14} y={40} fill="#b5cbe4" fontFamily="Titillium Web, sans-serif" fontSize="11">
                    {node.label}
                  </text>
                </g>
              );
            })}
          </g>
        </svg>

        <div className="gx-legend-bar">
          <span><i className="gx-dot" style={{ background: '#ddf13e' }} /> Selected ({selectedId})</span>
          <span><i className="gx-dot" style={{ background: '#5bb561' }} /> Younger / Ancestors ({ancestors.size})</span>
          <span><i className="gx-dot" style={{ background: '#1f5696' }} /> Older / Descendants ({descendants.size})</span>
          <span>DRAG TO PAN · WHEEL TO ZOOM · CLICK NODE FOR CONE</span>
        </div>
      </div>
    </div>
  );
}
