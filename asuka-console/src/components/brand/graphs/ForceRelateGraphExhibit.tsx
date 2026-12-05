import { useEffect, useMemo, useRef, useState } from 'react';

type NodeGroup = 'EVIDENCE' | 'CLAIM' | 'INTERPRETIVE';

interface RelateNode {
  id: string;
  label: string;
  type: string;
  group: NodeGroup;
  x: number;
  y: number;
  vx: number;
  vy: number;
}

interface RelateEdge {
  source: string;
  target: string;
  rel: string;
}

const INITIAL_NODES: readonly Omit<RelateNode, 'x' | 'y' | 'vx' | 'vy'>[] = [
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

const GRAPH_EDGES: readonly RelateEdge[] = [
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

const GROUP_COLOR: Record<NodeGroup, string> = {
  EVIDENCE: '#1f5696',
  CLAIM: '#5bb561',
  INTERPRETIVE: '#d94436',
};

function computeHopDistances(rootId: string, edges: readonly RelateEdge[]): Map<string, number> {
  const dist = new Map<string, number>([[rootId, 0]]);
  const queue = [rootId];
  while (queue.length > 0) {
    const curr = queue.shift()!;
    const d = dist.get(curr)!;
    if (d >= 2) continue;
    for (const e of edges) {
      const next = e.source === curr ? e.target : e.target === curr ? e.source : null;
      if (next && !dist.has(next)) {
        dist.set(next, d + 1);
        queue.push(next);
      }
    }
  }
  return dist;
}

export default function ForceRelateGraphExhibit() {
  const svgRef = useRef<SVGSVGElement | null>(null);
  const [selectedId, setSelectedId] = useState<string>('cs1');
  const [filter, setFilter] = useState<'ALL' | NodeGroup>('ALL');
  const [nodes, setNodes] = useState<RelateNode[]>(() =>
    INITIAL_NODES.map((n, i) => {
      const angle = (i / INITIAL_NODES.length) * Math.PI * 2;
      return {
        ...n,
        x: 420 + Math.cos(angle) * 165,
        y: 220 + Math.sin(angle) * 135,
        vx: 0,
        vy: 0,
      };
    }),
  );

  const draggingIdRef = useRef<string | null>(null);
  const nodesRef = useRef<RelateNode[]>(nodes);
  nodesRef.current = nodes;

  useEffect(() => {
    let rafId = 0;
    const width = 840;
    const height = 440;

    const step = () => {
      const curr = nodesRef.current.map((n) => ({ ...n }));
      const byId = new Map(curr.map((n) => [n.id, n]));

      for (let i = 0; i < curr.length; i++) {
        for (let j = i + 1; j < curr.length; j++) {
          const a = curr[i];
          const b = curr[j];
          const dx = b.x - a.x;
          const dy = b.y - a.y;
          const distSq = dx * dx + dy * dy + 25;
          const force = 2600 / distSq;
          const dist = Math.sqrt(distSq);
          const fx = (dx / dist) * force;
          const fy = (dy / dist) * force;
          a.vx -= fx;
          a.vy -= fy;
          b.vx += fx;
          b.vy += fy;
        }
      }

      for (const e of GRAPH_EDGES) {
        const a = byId.get(e.source);
        const b = byId.get(e.target);
        if (!a || !b) continue;
        const dx = b.x - a.x;
        const dy = b.y - a.y;
        const dist = Math.sqrt(dx * dx + dy * dy) || 1;
        const targetLen = 96;
        const pull = (dist - targetLen) * 0.018;
        const fx = (dx / dist) * pull;
        const fy = (dy / dist) * pull;
        a.vx += fx;
        a.vy += fy;
        b.vx -= fx;
        b.vy -= fy;
      }

      for (const n of curr) {
        if (n.id === draggingIdRef.current) {
          n.vx = 0;
          n.vy = 0;
          continue;
        }
        n.vx += (width / 2 - n.x) * 0.0028;
        n.vy += (height / 2 - n.y) * 0.0028;
        n.vx *= 0.84;
        n.vy *= 0.84;
        n.x = Math.min(width - 54, Math.max(54, n.x + n.vx));
        n.y = Math.min(height - 34, Math.max(34, n.y + n.vy));
      }

      setNodes(curr);
      rafId = requestAnimationFrame(step);
    };

    rafId = requestAnimationFrame(step);
    return () => cancelAnimationFrame(rafId);
  }, []);

  const hops = useMemo(() => computeHopDistances(selectedId, GRAPH_EDGES), [selectedId]);
  const nodeMap = useMemo(() => new Map(nodes.map((n) => [n.id, n])), [nodes]);

  const handlePointerMove = (e: React.PointerEvent<SVGSVGElement>) => {
    const dragId = draggingIdRef.current;
    const svg = svgRef.current;
    if (!dragId || !svg) return;
    const rect = svg.getBoundingClientRect();
    const sx = ((e.clientX - rect.left) / rect.width) * 840;
    const sy = ((e.clientY - rect.top) / rect.height) * 440;
    setNodes((prev) => prev.map((n) => (n.id === dragId ? { ...n, x: sx, y: sy, vx: 0, vy: 0 } : n)));
  };

  return (
    <div className="gx-card gx-card-dark">
      <div className="gx-toolbar">
        <div className="gx-toolbar-group">
          {(['ALL', 'EVIDENCE', 'CLAIM', 'INTERPRETIVE'] as const).map((g) => (
            <button
              key={g}
              type="button"
              className={filter === g ? 'dx-btn dx-btn-canvas dx-btn-canvas-active' : 'dx-btn dx-btn-canvas'}
              onClick={() => setFilter(g)}
            >
              {g}
            </button>
          ))}
        </div>
        <span className="dx-pill dx-pill-signal">
          2-HOP EXPANSION FROM: {nodeMap.get(selectedId)?.label ?? selectedId} ({hops.size} NODES)
        </span>
      </div>

      <div className="gx-svg-stage">
        <svg
          ref={svgRef}
          viewBox="0 0 840 440"
          className="gx-svg-canvas"
          onPointerMove={handlePointerMove}
          onPointerUp={() => {
            draggingIdRef.current = null;
          }}
          onPointerLeave={() => {
            draggingIdRef.current = null;
          }}
          role="img"
          aria-label="Interactive Force-Directed Relate Graph"
        >
          {GRAPH_EDGES.map((edge, idx) => {
            const a = nodeMap.get(edge.source);
            const b = nodeMap.get(edge.target);
            if (!a || !b) return null;
            const inHood = hops.has(edge.source) && hops.has(edge.target);
            return (
              <line
                key={`${edge.source}-${edge.target}-${idx}`}
                x1={a.x}
                y1={a.y}
                x2={b.x}
                y2={b.y}
                stroke={inHood ? '#5bb561' : '#1c3a5e'}
                strokeWidth={inHood ? 1.8 : 1}
                opacity={inHood ? 0.9 : 0.25}
              />
            );
          })}

          {nodes.map((node) => {
            const hop = hops.get(node.id);
            const matchesFilter = filter === 'ALL' || node.group === filter;
            const opacity = !matchesFilter ? 0.12 : hop === undefined ? 0.28 : 1;
            const ringColor =
              hop === 0 ? '#ddf13e' : hop === 1 ? '#5bb561' : hop === 2 ? '#1f5696' : GROUP_COLOR[node.group];

            return (
              <g
                key={node.id}
                transform={`translate(${node.x}, ${node.y})`}
                opacity={opacity}
                onPointerDown={() => {
                  draggingIdRef.current = node.id;
                  setSelectedId(node.id);
                }}
                style={{ cursor: 'grab' }}
              >
                <circle r={hop === 0 ? 15 : 10} fill="#081b33" stroke={ringColor} strokeWidth={hop === 0 ? 3 : 2} />
                <circle r={4} fill={GROUP_COLOR[node.group]} />
                <text y={-16} textAnchor="middle" fill={hop === 0 ? '#ddf13e' : '#f5f5f0'} fontFamily="Iosevka, monospace" fontSize="9.5">
                  {node.label}
                </text>
              </g>
            );
          })}
        </svg>

        <div className="gx-legend-bar">
          <span><i className="gx-dot" style={{ background: '#ddf13e' }} /> 0-Hop Focus</span>
          <span><i className="gx-dot" style={{ background: '#5bb561' }} /> 1-Hop Direct</span>
          <span><i className="gx-dot" style={{ background: '#1f5696' }} /> 2-Hop Neighborhood (FieldNotes)</span>
          <span>CLICK & DRAG ANY NODE</span>
        </div>
      </div>
    </div>
  );
}
