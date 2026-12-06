import { useEffect, useMemo, useRef, useState } from 'react';

export type NodeGroup = 'EVIDENCE' | 'CLAIM' | 'INTERPRETIVE';

export interface RelateNodeInput {
  id: string;
  label: string;
  type: string;
  group: NodeGroup;
}

interface RelateNode extends RelateNodeInput {
  x: number;
  y: number;
  vx: number;
  vy: number;
}

export interface RelateEdge {
  source: string;
  target: string;
  rel: string;
}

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

export default function ForceRelateGraphExhibit({
  nodes: initialNodes,
  edges,
  initialSelectedId,
}: {
  nodes: readonly RelateNodeInput[];
  edges: readonly RelateEdge[];
  initialSelectedId?: string;
}) {
  const svgRef = useRef<SVGSVGElement | null>(null);
  const [selectedId, setSelectedId] = useState<string>(initialSelectedId ?? initialNodes[0]?.id ?? '');
  const [filter, setFilter] = useState<'ALL' | NodeGroup>('ALL');
  const [nodes, setNodes] = useState<RelateNode[]>(() =>
    initialNodes.map((n, i) => {
      const angle = (i / Math.max(1, initialNodes.length)) * Math.PI * 2;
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

      for (const e of edges) {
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
  }, [edges]);

  const hops = useMemo(() => computeHopDistances(selectedId, edges), [selectedId, edges]);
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
          {edges.map((edge, idx) => {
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
