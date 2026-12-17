import { useState, useEffect, useRef } from 'react';
import { useNavigate } from 'react-router-dom';
import { api } from '../api';
import { connectWS, disconnectWS } from '../ws';

type MapNodeInfo = {
  nodeId: number;
  number?: number;
  nodeType: string;
  title: string;
};

type MapEdgeInfo = {
  fromNodeId: number;
  toNodeId: number;
};

type GameplayState = {
  participantId: number;
  sessionId: number;
  currentNodeId?: number;
  checkpointNodeId?: number;
  score: number;
  errorCount: number;
  totalAttempts: number;
  correctAttempts: number;
  finished: boolean;
  taskType?: string;
  question?: string;
  options?: string[];
  appliedPenalty?: string | null;
  awaitingRouteChoice?: boolean;
  sessionStatus?: string;
  routeOptions?: MapNodeInfo[];
  mapNodes?: MapNodeInfo[];
  mapEdges?: MapEdgeInfo[];
};

const NODE_WIDTH = 140;
const NODE_HEIGHT = 60;

function nodeFill(nodeType: string): { fill: string; stroke: string } {
  switch (nodeType) {
    case 'START': return { fill: '#dcfce7', stroke: '#16a34a' };
    case 'FINISH': return { fill: '#fee2e2', stroke: '#dc2626' };
    case 'RESERVE': return { fill: '#fef3c7', stroke: '#d97706' };
    case 'TASK': return { fill: '#dbeafe', stroke: '#2563eb' };
    default: return { fill: '#f3f4f6', stroke: '#6b7280' };
  }
}

function layoutNodes(nodes: MapNodeInfo[], edges: MapEdgeInfo[], startNodeId: number | undefined) {
  const positions = new Map<number, { x: number; y: number; layer: number }>();
  if (nodes.length === 0) return { positions, width: 800, height: 320 };

  const adjacency = new Map<number, number[]>();
  nodes.forEach((n) => adjacency.set(n.nodeId, []));
  edges.forEach((e) => {
    if (adjacency.has(e.fromNodeId)) adjacency.get(e.fromNodeId)!.push(e.toNodeId);
  });

  const start = startNodeId ?? nodes[0].nodeId;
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

  nodes.forEach((n) => {
    if (!layerById.has(n.nodeId)) {
      maxLayer += 1;
      layerById.set(n.nodeId, maxLayer);
    }
  });

  const indexInLayer = new Map<number, number>();
  nodes.forEach((n) => {
    const layer = layerById.get(n.nodeId) ?? 0;
    const index = indexInLayer.get(layer) ?? 0;
    indexInLayer.set(layer, index + 1);
    positions.set(n.nodeId, { x: 70 + layer * 210, y: 60 + index * 120, layer });
  });

  const width = Math.max(800, (maxLayer + 1) * 210 + 140);
  const maxInLayer = Math.max(1, ...Array.from(indexInLayer.values()));
  const height = Math.max(320, maxInLayer * 120 + 100);
  return { positions, width, height };
}

export default function Gameplay() {
  const navigate = useNavigate();
  // Capture the token once for this tab instance. Reading storage during every
  // render previously allowed a join in another tab to silently switch this
  // tab to the newly joined participant.
  const [guestToken] = useState(() => sessionStorage.getItem('aspso_guest_token'));
  const expectedParticipantIdRef = useRef<number | null>(null);
  const [state, setState] = useState<GameplayState | null>(null);
  const [loading, setLoading] = useState(true);
  const [answer, setAnswer] = useState('');
  const [startedAt, setStartedAt] = useState(() => Date.now());
  const [routeChoice, setRouteChoice] = useState<number | null>(null);
  const [selectedOptions, setSelectedOptions] = useState<string[]>([]);
  const wsConnectedRef = useRef(false);
  const pollRef = useRef<ReturnType<typeof setInterval> | null>(null);

  useEffect(() => {
    if (!guestToken) {
      navigate('/join');
      return;
    }
    loadState();
    startPolling();
    return () => {
      stopPolling();
      disconnectWS();
    };
  }, [guestToken]);

  useEffect(() => {
    setAnswer('');
    setSelectedOptions([]);
    setRouteChoice(null);
    setStartedAt(Date.now());
  }, [state?.currentNodeId]);

  const startPolling = () => {
    pollRef.current = setInterval(() => {
      loadState();
    }, 3000);
  };

  const stopPolling = () => {
    if (pollRef.current) {
      clearInterval(pollRef.current);
      pollRef.current = null;
    }
  };

  const loadState = async () => {
    try {
      await api.gameplayInitialize(guestToken!);
      const res = await api.gameplayState(guestToken!);
      const data: any = res.data as any;
      if (!data) return;

      // The first successful response fixes the identity of this tab. Polling
      // must never replace it with another participant's state.
      if (expectedParticipantIdRef.current == null) {
        expectedParticipantIdRef.current = data.participantId;
      } else if (data.participantId !== expectedParticipantIdRef.current) {
        return;
      }

      setState(data);
      const sessionId = data.sessionId;
      if (sessionId && !wsConnectedRef.current) {
        connectWS(
          (msg: any) => {
            const next = msg?.state ?? msg;
            const incomingParticipantId = msg?.participantId ?? next?.participantId;
            // The session topic is shared: ignore state belonging to another participant.
            if (incomingParticipantId !== expectedParticipantIdRef.current) return;
            setState((prev: any) => {
              if (!prev || incomingParticipantId !== prev.participantId) return prev;
              return {
                ...prev,
                ...next,
                participantId: prev.participantId,
                sessionId: prev.sessionId,
              };
            });
          },
          () => {},
          String(sessionId)
        );
        wsConnectedRef.current = true;
      }
      setLoading(false);
    } catch (err: any) {
      setLoading(false);
    }
  };

  const submitAnswer = async () => {
    if (!state) return;
    const baseAnswer = {
      timeSpentSec: Math.max(1, Math.round((Date.now() - startedAt) / 1000)),
    };
    const answerPayload = state.taskType === 'MULTI_CHOICE'
      ? { selectedOptions, ...baseAnswer }
      : { selectedOption: answer, ...baseAnswer };
    try {
      await api.gameplayAnswer(guestToken!, crypto.randomUUID(), state.currentNodeId || 0, answerPayload);
      setStartedAt(Date.now());
      setAnswer('');
      setSelectedOptions([]);
      setRouteChoice(null);
      await loadState();
    } catch (err: any) {
      alert(err.message);
    }
  };

  const chooseRoute = async (nodeId: number) => {
    if (!guestToken) return;
    try {
      await api.gameplayChooseRoute(guestToken!, nodeId);
      setRouteChoice(null);
      await loadState();
    } catch (err: any) {
      alert(err.message);
    }
  };

  if (loading) return <div className="p-6 text-center">Загрузка...</div>;
  if (!guestToken) return <div className="p-6 text-center">Необходимо присоединиться к сессии</div>;
  if (!state) return <div className="p-6 text-center">Нет данных о состоянии</div>;

  const { mapNodes = [], mapEdges = [], currentNodeId, finished, awaitingRouteChoice, sessionStatus } = state;
  const layout = layoutNodes(mapNodes, mapEdges, currentNodeId);
  const currentNodeNumber = mapNodes.find((n) => n.nodeId === currentNodeId)?.number;
  const isSessionFinished = sessionStatus === 'FINISHED';

  // Results screen: session is finished by teacher
  if (isSessionFinished) {
    return (
      <div className="p-6">
        <h1 className="text-2xl font-bold mb-4">Итоги соревнования</h1>
        <div className="bg-white p-4 rounded shadow mb-6">
          <p>Ваш счёт: <span className="font-bold text-blue-600 text-xl">{state.score}</span></p>
          <p>Ошибок: <span className="text-red-600 font-bold">{state.errorCount}</span></p>
          <p>Попыток: {state.totalAttempts}</p>
          <p>Статус сессии: <span className="font-bold text-green-600">Завершена</span></p>
        </div>
        <div className="flex gap-3">
          <button
            onClick={() => navigate('/join')}
            className="bg-gray-200 hover:bg-gray-300 text-gray-800 px-4 py-2 rounded-md"
          >
            Новый вход
          </button>
        </div>
        <p className="text-sm text-gray-500 mt-4">
          Детальный рейтинг доступен учителю на странице мониторинга сессии.
        </p>
      </div>
    );
  }

  // Waiting screen: participant finished but session is still active
  if (finished) {
    return (
      <div className="p-6 text-center">
        <div className="bg-yellow-50 border border-yellow-200 p-8 rounded-lg shadow inline-block">
          <h2 className="text-xl font-bold text-yellow-800 mb-2">Финиш достигнут!</h2>
          <p className="text-gray-700 mb-4">Вы завершили прохождение маршрута.</p>
          <p className="text-lg font-bold text-blue-600">Ваш счёт: {state.score}</p>
        </div>
        <div className="mt-6 p-4 bg-blue-50 border border-blue-200 rounded-lg">
          <h3 className="text-sm font-bold text-blue-800 mb-2">Ожидание завершения теста</h3>
          <p className="text-blue-700">Тест ещё не окончен учителем. Дождитесь завершения соревнования, чтобы увидеть итоговый рейтинг.</p>
          <p className="text-xs text-gray-500 mt-2">Страница обновится автоматически после завершения сессии.</p>
        </div>
        <div className="mt-6">
          <button
            onClick={() => navigate('/join')}
            className="bg-gray-200 hover:bg-gray-300 text-gray-800 px-4 py-2 rounded-md"
          >
            Выйти
          </button>
        </div>
      </div>
    );
  }

  // Normal gameplay: question or route choice
  return (
    <div className="p-6">
      <h1 className="text-2xl font-bold mb-4">Прохождение маршрута</h1>
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6">
        {/* Left: Graph */}
        <div className="lg:col-span-5">
          <div className="bg-white p-4 rounded shadow">
            <h2 className="text-lg font-bold mb-2">Карта маршрута</h2>
            <p className="text-xs text-gray-500 mb-4">Ваша позиция подсвечена синим</p>
            <div className="border rounded bg-white overflow-auto max-h-[500px]">
              {mapNodes.length === 0 ? (
                <div className="text-gray-400 text-center py-20 px-4">Карта не загружена</div>
              ) : (
                <svg
                  viewBox={`0 0 ${layout.width} ${layout.height}`}
                  className="min-w-full"
                  style={{ minHeight: 440, touchAction: 'none' }}
                  role="img"
                  aria-label="Граф маршрута"
                >
                  <defs>
                    <marker id="edge-arrow" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7" orient="auto-start-reverse">
                      <path d="M 0 0 L 10 5 L 0 10 z" fill="#374151" />
                    </marker>
                  </defs>

                  {mapEdges.map((edge) => {
                    const from = layout.positions.get(edge.fromNodeId);
                    const to = layout.positions.get(edge.toNodeId);
                    if (!from || !to) return null;
                    const isCurrent = edge.fromNodeId === currentNodeId || edge.toNodeId === currentNodeId;
                    return (
                      <line
                        key={edge.fromNodeId + '-' + edge.toNodeId}
                        x1={from.x + NODE_WIDTH / 2}
                        y1={from.y + NODE_HEIGHT / 2}
                        x2={to.x + NODE_WIDTH / 2}
                        y2={to.y + NODE_HEIGHT / 2}
                        stroke={isCurrent ? '#2563eb' : '#9ca3af'}
                        strokeWidth={isCurrent ? 3 : 2}
                        markerEnd="url(#edge-arrow)"
                      />
                    );
                  })}

                  {mapNodes.map((node) => {
                    const pos = layout.positions.get(node.nodeId)!;
                    const colors = nodeFill(node.nodeType);
                    const isCurrent = node.nodeId === currentNodeId;
                    const isFinish = node.nodeType === 'FINISH';
                    return (
                      <g key={node.nodeId} className="cursor-pointer">
                        <rect
                          x={pos.x}
                          y={pos.y}
                          width={NODE_WIDTH}
                          height={NODE_HEIGHT}
                          rx={10}
                          fill={isCurrent ? '#bfdbfe' : colors.fill}
                          stroke={isCurrent ? '#2563eb' : colors.stroke}
                          strokeWidth={isCurrent || isFinish ? 4 : 2}
                        />
                        <text x={pos.x + NODE_WIDTH / 2} y={pos.y + 22} textAnchor="middle" fontSize="13" fontWeight="700" fill="#111827">
                          №{node.number ?? node.nodeId} {node.nodeType}
                        </text>
                        <text x={pos.x + NODE_WIDTH / 2} y={pos.y + 40} textAnchor="middle" fontSize="11" fill="#374151">
                          {node.title.length > 20 ? `${node.title.slice(0, 20)}…` : node.title}
                        </text>
                      </g>
                    );
                  })}
                </svg>
              )}
            </div>
          </div>
        </div>

        {/* Right: Status + Question/Route */}
        <div className="lg:col-span-7">
          <div className="bg-white p-4 rounded shadow">
            <h2 className="text-lg font-bold mb-2">Статус</h2>
            <p>Счёт: <span className="font-bold text-blue-600">{state.score}</span></p>
            <p>Ошибок: <span className="text-red-600 font-bold">{state.errorCount}</span></p>
            <p>Попыток: {state.totalAttempts}</p>
            <p>Текущий узел: {currentNodeNumber ? `№${currentNodeNumber}` : '—'}</p>
          </div>

          {awaitingRouteChoice && state.routeOptions && state.routeOptions.length > 0 ? (
            <div className="mt-6 bg-blue-50 border border-blue-200 p-4 rounded shadow">
              <h2 className="text-lg font-bold mb-3">Выберите маршрут</h2>
              <p className="text-sm text-blue-800 mb-4">Ответ верный. Выберите следующий узел:</p>
              <div className="space-y-2">
                {state.routeOptions.map((node) => (
                  <button
                    key={node.nodeId}
                    type="button"
                    onClick={() => chooseRoute(node.nodeId)}
                    className={`w-full text-left p-3 border rounded-md text-sm ${
                      routeChoice === node.nodeId
                        ? 'border-blue-600 bg-blue-100 text-blue-900 font-semibold'
                        : 'border-gray-300 bg-white hover:bg-gray-50'
                    }`}
                  >
                    №{node.number ?? node.nodeId} {node.nodeType} — {node.title}
                  </button>
                ))}
              </div>
            </div>
          ) : (
            <div className="mt-6 bg-white p-4 rounded shadow">
              <h2 className="text-lg font-bold mb-2">Задание</h2>
              <p className="mb-4">{state.question || 'Выберите или введите вариант ответа:'}</p>

              {state.taskType === 'MULTI_CHOICE' && Array.isArray(state.options) && state.options.length > 0 ? (
                <div className="space-y-2 mb-4">
                  <p className="text-sm text-gray-600">Отметьте все правильные варианты.</p>
                  {state.options.map((option: string) => (
                    <label
                      key={option}
                      className={`flex items-center gap-3 px-3 py-2 border rounded-md cursor-pointer ${
                        selectedOptions.includes(option) ? 'border-blue-600 bg-blue-50' : 'border-gray-300 hover:bg-gray-50'
                      }`}
                    >
                      <input
                        type="checkbox"
                        checked={selectedOptions.includes(option)}
                        onChange={(e) => {
                          setSelectedOptions((prev) => e.target.checked
                            ? [...prev, option]
                            : prev.filter((value) => value !== option));
                        }}
                      />
                      <span>{option}</span>
                    </label>
                  ))}
                </div>
              ) : Array.isArray(state.options) && state.options.length > 0 ? (
                <div className="space-y-2 mb-4">
                  {state.options.map((option: string) => (
                    <button
                      key={option}
                      type="button"
                      onClick={() => setAnswer(option)}
                      className={`block w-full text-left px-3 py-2 border rounded-md ${
                        answer === option ? 'border-blue-600 bg-blue-50' : 'border-gray-300 hover:bg-gray-50'
                      }`}
                    >
                      {option}
                    </button>
                  ))}
                </div>
              ) : (
                <div className="space-y-2 mb-4">
                  <input
                    type={state.taskType === 'NUMBER' ? 'number' : 'text'}
                    value={answer}
                    onChange={(e) => setAnswer(e.target.value)}
                    className="w-full px-3 py-2 border border-gray-300 rounded-md"
                    placeholder={state.taskType === 'NUMBER' ? 'Введите число' : 'Введите вариант ответа'}
                  />
                </div>
              )}

              <button
                onClick={submitAnswer}
                disabled={state.taskType === 'MULTI_CHOICE' ? selectedOptions.length === 0 : !answer.trim()}
                className="w-full bg-blue-600 hover:bg-blue-700 disabled:bg-gray-300 text-white py-2 rounded-md"
              >
                Отправить ответ
              </button>
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
