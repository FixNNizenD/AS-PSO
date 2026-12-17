import { useEffect, useMemo, useState } from 'react';
import { useParams } from 'react-router-dom';
import { api } from '../api';
import { connectWS, disconnectWS } from '../ws';

type MonitorNode = {
  id: number;
  number?: number;
  title?: string;
  nodeType: string;
};

type MonitorEdge = {
  id: number;
  fromNodeId: number;
  toNodeId: number;
  isBlockable?: boolean;
};

const NODE_WIDTH = 170;
const NODE_HEIGHT = 64;

function nodeFill(nodeType: string): { fill: string; stroke: string } {
  switch (nodeType) {
    case 'START': return { fill: '#dcfce7', stroke: '#16a34a' };
    case 'FINISH': return { fill: '#fee2e2', stroke: '#dc2626' };
    case 'RESERVE': return { fill: '#fef3c7', stroke: '#d97706' };
    case 'TASK': return { fill: '#dbeafe', stroke: '#2563eb' };
    default: return { fill: '#f3f4f6', stroke: '#6b7280' };
  }
}

function nodeNumber(node: MonitorNode, nodes: MonitorNode[]): number {
  if (typeof node.number === 'number') return node.number;
  const index = nodes.findIndex((n) => n.id === node.id);
  return index >= 0 ? index + 1 : node.id;
}

function nodeLabel(node: MonitorNode, nodes: MonitorNode[]): string {
  return `№${nodeNumber(node, nodes)} ${node.nodeType}${node.title ? ` — ${node.title}` : ''}`;
}

function truncate(text: string, max = 22): string {
  return text.length > max ? `${text.slice(0, max)}…` : text;
}

function formatDuration(totalSec: number): string {
  const safe = Math.max(0, Math.floor(totalSec));
  const hours = Math.floor(safe / 3600);
  const minutes = Math.floor((safe % 3600) / 60);
  const seconds = safe % 60;
  const mm = String(minutes).padStart(2, '0');
  const ss = String(seconds).padStart(2, '0');
  return hours > 0 ? `${hours}:${mm}:${ss}` : `${mm}:${ss}`;
}

function layoutNodes(nodes: MonitorNode[], edges: MonitorEdge[]) {
  const positions = new Map<number, { x: number; y: number; layer: number }>();
  if (nodes.length === 0) return { positions, width: 800, height: 360 };

  const adjacency = new Map<number, number[]>();
  nodes.forEach((node) => adjacency.set(node.id, []));
  edges.forEach((edge) => {
    if (adjacency.has(edge.fromNodeId)) adjacency.get(edge.fromNodeId)!.push(edge.toNodeId);
  });

  const start = nodes.find((node) => node.nodeType === 'START')?.id ?? nodes[0].id;
  const layerById = new Map<number, number>();
  const queue: number[] = [start];
  layerById.set(start, 0);
  let maxLayer = 0;

  for (let i = 0; i < queue.length; i += 1) {
    const current = queue[i];
    const currentLayer = layerById.get(current) ?? 0;
    (adjacency.get(current) ?? []).forEach((next) => {
      if (!layerById.has(next)) {
        layerById.set(next, currentLayer + 1);
        maxLayer = Math.max(maxLayer, currentLayer + 1);
        queue.push(next);
      }
    });
  }

  nodes.forEach((node) => {
    if (!layerById.has(node.id)) {
      maxLayer += 1;
      layerById.set(node.id, maxLayer);
    }
  });

  const indexInLayer = new Map<number, number>();
  nodes.forEach((node) => {
    const layer = layerById.get(node.id) ?? 0;
    const index = indexInLayer.get(layer) ?? 0;
    indexInLayer.set(layer, index + 1);
    positions.set(node.id, { x: 70 + layer * 230, y: 110 + index * 140, layer });
  });

  const width = Math.max(800, (maxLayer + 1) * 230 + 160);
  const maxInLayer = Math.max(1, ...Array.from(indexInLayer.values()));
  const height = Math.max(360, maxInLayer * 140 + 140);
  return { positions, width, height };
}

export default function Monitoring() {
  const { id } = useParams();
  const [session, setSession] = useState<any>(null);
  const [participants, setParticipants] = useState<any[]>([]);
  const [routeMap, setRouteMap] = useState<any>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [actionLoading, setActionLoading] = useState(false);
  const [now, setNow] = useState(() => Date.now());

  const nodes: MonitorNode[] = useMemo(() => (routeMap?.nodes ?? []) as MonitorNode[], [routeMap]);
  const edges: MonitorEdge[] = useMemo(() => (routeMap?.edges ?? []) as MonitorEdge[], [routeMap]);
  const layout = useMemo(() => layoutNodes(nodes, edges), [nodes, edges]);

  const participantsByNode = useMemo(() => {
    const grouped = new Map<number, any[]>();
    participants.forEach((participant) => {
      if (participant.currentNodeId == null) return;
      const list = grouped.get(participant.currentNodeId) ?? [];
      list.push(participant);
      grouped.set(participant.currentNodeId, list);
    });
    return grouped;
  }, [participants]);

  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), 1000);
    return () => clearInterval(timer);
  }, []);

  const loadData = async (includeMap = true) => {
    if (!id) return;
    const [sessionRes, participantsRes] = await Promise.all([
      api.sessionGet(Number(id)),
      api.sessionParticipants(Number(id)),
    ]);
    const loadedSession = sessionRes.data as any;
    setSession(loadedSession);
    setParticipants((participantsRes.data as any[]) || []);

    if (includeMap && loadedSession?.mapId) {
      try {
        const mapRes = await api.mapGet(loadedSession.mapId);
        setRouteMap(mapRes.data as any);
      } catch (err) {
        console.error('Failed to load map for monitoring', err);
      }
    }
  };

  useEffect(() => {
    if (!id) return;
    loadData(true)
      .then(() => {
        setLoading(false);
        connectWS(
          () => {
            loadData(false).catch((err) => console.error(err));
          },
          () => {},
          String(id)
        );
      })
      .catch((err) => {
        console.error(err);
        setError('Не удалось загрузить сессию');
        setLoading(false);
      });
    return () => disconnectWS();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [id]);

  const runAction = async (action: () => Promise<unknown>, successStatus: string) => {
    setActionLoading(true);
    setError('');
    try {
      await action();
      await loadData(false);
      if (successStatus) {
        // Status comes from a fresh GET in loadData.
      }
    } catch (err: any) {
      setError(err.message || 'Не удалось выполнить действие');
    } finally {
      setActionLoading(false);
    }
  };

  const finishEarly = async () => {
    if (!session) return;
    const label = session.status === 'ACTIVE' ? 'досрочно' : '';
    if (!window.confirm(`Завершить сессию ${label}? Участники больше не смогут отвечать.`)) return;
    await runAction(() => api.sessionFinish(Number(id)), 'FINISHED');
  };

  if (loading) return <div className="p-6 text-center">Загрузка...</div>;
  if (!session) return <div className="p-6 text-center">Сессия не найдена</div>;

  const durationSec = Number(session.durationSec ?? 0);
  const startedAtMs = session.startedAt ? new Date(session.startedAt).getTime() : null;
  const elapsedSec = startedAtMs ? Math.max(0, Math.floor((now - startedAtMs) / 1000)) : 0;
  const remainingSec = session.status === 'FINISHED' || session.status === 'CANCELLED'
    ? 0
    : session.status === 'ACTIVE' && startedAtMs
      ? Math.max(0, durationSec - elapsedSec)
      : durationSec;
  const isFinished = session.status === 'FINISHED' || session.status === 'CANCELLED';

  return (
    <div className="p-6">
      <div className="flex justify-between items-start mb-6 gap-4 flex-wrap">
        <div>
          <h1 className="text-2xl font-bold">Мониторинг сессии</h1>
          <p className="text-gray-600">
            Код комнаты: <span className="font-mono font-semibold">{session.roomCode}</span> | Статус: {session.status}
            {' | '}Осталось времени: <span className="font-bold text-blue-700">{formatDuration(remainingSec)}</span>
            {' | '}Длительность: {formatDuration(durationSec)}
          </p>
          {session.status === 'ACTIVE' && startedAtMs && (
            <p className="text-sm text-gray-500">Прошло: {formatDuration(elapsedSec)}</p>
          )}
          {isFinished && <p className="text-sm text-green-700 font-medium">Сессия завершена</p>}
        </div>
        <div className="flex gap-2 flex-wrap">
          {(session.status === 'PREPARING') && (
            <button
              onClick={() => runAction(() => api.sessionOpen(Number(id)), 'WAITING')}
              disabled={actionLoading}
              className="bg-blue-600 hover:bg-blue-700 disabled:bg-blue-300 text-white px-4 py-2 rounded-md"
            >
              Открыть комнату
            </button>
          )}
          {session.status === 'WAITING' && (
            <button
              onClick={() => runAction(() => api.sessionStart(Number(id)), 'ACTIVE')}
              disabled={actionLoading}
              className="bg-green-600 hover:bg-green-700 disabled:bg-green-300 text-white px-4 py-2 rounded-md"
            >
              Запустить сессию
            </button>
          )}
          {(session.status === 'PREPARING' || session.status === 'WAITING' || session.status === 'ACTIVE') && (
            <button
              onClick={finishEarly}
              disabled={actionLoading}
              className="bg-red-600 hover:bg-red-700 disabled:bg-red-300 text-white px-4 py-2 rounded-md"
            >
              {actionLoading ? 'Выполнение...' : session.status === 'ACTIVE' ? 'Завершить досрочно' : 'Завершить сессию'}
            </button>
          )}
        </div>
      </div>

      {error && <div className="mb-4 p-3 rounded-md bg-red-50 text-red-700 border border-red-200">{error}</div>}

      <div className="bg-white p-4 rounded shadow mb-6">
        <h2 className="text-lg font-bold mb-2">Карта участников</h2>
        <p className="text-xs text-gray-500 mb-4">
          Неинтерактивная карта: псевдонимы расположены над узлами, на которых находятся участники.
        </p>
        <div className="border rounded bg-white overflow-auto max-h-[560px] pointer-events-none">
          {nodes.length === 0 ? (
            <div className="text-gray-400 text-center py-20 px-4">Карта не загружена</div>
          ) : (
            <svg
              viewBox={`0 0 ${layout.width} ${layout.height}`}
              className="min-w-full"
              style={{ minHeight: 360 }}
              role="img"
              aria-label="Карта участников"
            >
              <defs>
                <marker id="monitor-edge-arrow" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7" orient="auto-start-reverse">
                  <path d="M 0 0 L 10 5 L 0 10 z" fill="#374151" />
                </marker>
              </defs>

              {edges.map((edge) => {
                const from = layout.positions.get(edge.fromNodeId);
                const to = layout.positions.get(edge.toNodeId);
                if (!from || !to) return null;
                return (
                  <line
                    key={edge.id}
                    x1={from.x + NODE_WIDTH / 2}
                    y1={from.y + NODE_HEIGHT / 2}
                    x2={to.x + NODE_WIDTH / 2}
                    y2={to.y + NODE_HEIGHT / 2}
                    stroke="#9ca3af"
                    strokeWidth={2}
                    markerEnd="url(#monitor-edge-arrow)"
                  />
                );
              })}

              {nodes.map((node) => {
                const pos = layout.positions.get(node.id)!;
                const colors = nodeFill(node.nodeType);
                const here = participantsByNode.get(node.id) ?? [];
                return (
                  <g key={node.id}>
                    {here.map((participant: any, index: number) => {
                      const label = truncate(String(participant.displayName ?? 'Участник'));
                      const labelWidth = Math.max(82, label.length * 8 + 18);
                      const labelX = pos.x + NODE_WIDTH / 2 - labelWidth / 2;
                      const labelY = pos.y - 34 - index * 24;
                      return (
                        <g key={participant.id}>
                          <rect x={labelX} y={labelY} width={labelWidth} height={20} rx={10} fill="#111827" />
                          <text x={pos.x + NODE_WIDTH / 2} y={labelY + 14} textAnchor="middle" fontSize="11" fontWeight="700" fill="#ffffff">
                            {label}
                          </text>
                        </g>
                      );
                    })}
                    <rect
                      x={pos.x}
                      y={pos.y}
                      width={NODE_WIDTH}
                      height={NODE_HEIGHT}
                      rx={12}
                      fill={colors.fill}
                      stroke={colors.stroke}
                      strokeWidth={here.length > 0 ? 4 : 2}
                    />
                    <text x={pos.x + NODE_WIDTH / 2} y={pos.y + 22} textAnchor="middle" fontSize="13" fontWeight="700" fill="#111827">
                      №{nodeNumber(node, nodes)} {node.nodeType}
                    </text>
                    <text x={pos.x + NODE_WIDTH / 2} y={pos.y + 42} textAnchor="middle" fontSize="11" fill="#374151">
                      {truncate(node.title || node.nodeType, 24)}
                    </text>
                    {here.length > 0 && (
                      <text x={pos.x + NODE_WIDTH / 2} y={pos.y + 58} textAnchor="middle" fontSize="10" fill="#1d4ed8">
                        участников: {here.length}
                      </text>
                    )}
                  </g>
                );
              })}
            </svg>
          )}
        </div>
      </div>

      <div className="bg-white p-4 rounded shadow mb-6">
        <h2 className="text-lg font-bold mb-2">Участники</h2>
        <table className="w-full">
          <thead>
            <tr className="border-b">
              <th className="text-left py-2">Имя</th>
              <th className="text-left py-2">Текущий узел</th>
              <th className="text-left py-2">Баллы</th>
              <th className="text-left py-2">Ошибки</th>
              <th className="text-left py-2">Попытки</th>
              <th className="text-left py-2">Статус</th>
            </tr>
          </thead>
          <tbody>
            {participants.map((p: any) => {
              const node = nodes.find((n) => n.id === p.currentNodeId);
              return (
                <tr key={p.id} className="border-b">
                  <td className="py-2">{p.displayName}</td>
                  <td className="py-2">{node ? nodeLabel(node, nodes) : (p.currentNodeId ?? '—')}</td>
                  <td className="py-2">{p.score}</td>
                  <td className="py-2">{p.errorCount}</td>
                  <td className="py-2">{p.totalAttempts ?? 0}</td>
                  <td className="py-2">{p.finished ? 'Финиш' : 'В маршруте'}</td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
    </div>
  );
}
