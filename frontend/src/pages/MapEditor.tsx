import { useState, useEffect, useMemo, useRef } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { api } from '../api';
import { useAuthStore } from '../store';

type EditorNode = {
  id: number;
  nodeType: string;
  taskType?: string;
  taskConfig?: Record<string, any>;
  difficulty?: number;
  points?: number;
};

type EditorEdge = {
  id: number;
  fromNodeId: number;
  toNodeId: number;
  isBlockable?: boolean;
};

type NodePos = { x: number; y: number };

const NODE_WIDTH = 150;
const NODE_HEIGHT = 64;

const NODE_TYPES = [
  { value: 'START', label: 'START — старт' },
  { value: 'TASK', label: 'TASK — задание' },
  { value: 'RESERVE', label: 'RESERVE — резервный/тренировочный' },
  { value: 'FINISH', label: 'FINISH — финиш' },
];

function nodeTitle(node: EditorNode): string {
  const question = node.taskConfig?.question;
  if (typeof question === 'string' && question.trim()) return question;
  return node.taskType || node.nodeType;
}

function nodeFill(nodeType: string): { fill: string; stroke: string } {
  switch (nodeType) {
    case 'START':
      return { fill: '#dcfce7', stroke: '#16a34a' };
    case 'FINISH':
      return { fill: '#fee2e2', stroke: '#dc2626' };
    case 'RESERVE':
      return { fill: '#fef3c7', stroke: '#d97706' };
    case 'TASK':
      return { fill: '#dbeafe', stroke: '#2563eb' };
    default:
      return { fill: '#f3f4f6', stroke: '#6b7280' };
  }
}

function layoutNodes(nodes: EditorNode[], edges: EditorEdge[], overrides: Record<number, NodePos> = {}) {
  const positions = new Map<number, { x: number; y: number; layer: number }>();
  if (nodes.length === 0) return { positions, width: 800, height: 320 };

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

  // Недостижимые по рёбрам узлы (например, резервные) ставим после достижимых слоёв.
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
    // Позиция, которую пользователь перетащил вручную, важнее автораскладки.
    const override = overrides[node.id];
    positions.set(node.id, {
      x: override ? Math.max(0, override.x) : 70 + layer * 200,
      y: override ? Math.max(0, override.y) : 60 + index * 115,
      layer,
    });
  });

  let width = Math.max(800, (maxLayer + 1) * 200 + 120);
  const maxInLayer = Math.max(1, ...Array.from(indexInLayer.values()));
  let height = Math.max(320, maxInLayer * 115 + 80);
  // Холст расширяется под перетащенные за пределы автораскладки узлы.
  positions.forEach((pos) => {
    width = Math.max(width, pos.x + NODE_WIDTH + 40);
    height = Math.max(height, pos.y + NODE_HEIGHT + 40);
  });
  return { positions, width, height };
}

export default function MapEditor() {
  const { id } = useParams();
  const navigate = useNavigate();
  const { user } = useAuthStore();
  const [map, setMap] = useState<any>(null);
  const [loading, setLoading] = useState(false);
  const [savingNode, setSavingNode] = useState(false);
  const [savingEdge, setSavingEdge] = useState(false);
  const [validation, setValidation] = useState<{ valid: boolean; errors: string[] } | null>(null);
  const [newNodeType, setNewNodeType] = useState('TASK');
  const [newNodeTitle, setNewNodeTitle] = useState('');
  const [edgeFromId, setEdgeFromId] = useState<number | null>(null);
  const [edgeToId, setEdgeToId] = useState<number | null>(null);
  const [status, setStatus] = useState('');
  const [error, setError] = useState('');
  const [mapsList, setMapsList] = useState<any[]>([]);
  const [loadingMaps, setLoadingMaps] = useState(false);
  const [selectedNodeId, setSelectedNodeId] = useState<number | null>(null);
  const [deletingNode, setDeletingNode] = useState(false);
  // Ручные позиции узлов (перетаскивание). Хранятся в localStorage по карте:
  // в DTO бэкенда координат нет, раскладка — представление, а не предметная область.
  const [posOverrides, setPosOverrides] = useState<Record<number, NodePos>>({});
  const [draggingId, setDraggingId] = useState<number | null>(null);
  const svgRef = useRef<SVGSVGElement | null>(null);
  const posOverridesRef = useRef<Record<number, NodePos>>({});
  const dragRef = useRef<{
    nodeId: number;
    startSvgX: number;
    startSvgY: number;
    origX: number;
    origY: number;
    moved: boolean;
  } | null>(null);
  const suppressClickRef = useRef(false);

  const nodes: EditorNode[] = useMemo(() => (map?.nodes ?? []) as EditorNode[], [map]);
  const edges: EditorEdge[] = useMemo(() => (map?.edges ?? []) as EditorEdge[], [map]);
  const layout = useMemo(() => layoutNodes(nodes, edges, posOverrides), [nodes, edges, posOverrides]);
  const selectedNode = nodes.find((n) => n.id === selectedNodeId) ?? null;
  const selectedNodeEdgeCount = selectedNode
    ? edges.filter((e) => e.fromNodeId === selectedNode.id || e.toNodeId === selectedNode.id).length
    : 0;

  const positionsStorageKey = (mapId: number | string) => `aspso_node_pos_${mapId}`;

  const applyOverrides = (next: Record<number, NodePos>) => {
    posOverridesRef.current = next;
    setPosOverrides(next);
  };

  const persistOverrides = (next: Record<number, NodePos>) => {
    applyOverrides(next);
    if (id) {
      try {
        localStorage.setItem(positionsStorageKey(id), JSON.stringify(next));
      } catch {
        // Переполнение/недоступность localStorage не должно ломать редактор.
      }
    }
  };

  useEffect(() => {
    if (!id) {
      applyOverrides({});
      return;
    }
    try {
      const raw = localStorage.getItem(positionsStorageKey(id));
      const parsed = raw ? (JSON.parse(raw) as Record<string, NodePos>) : {};
      const clean: Record<number, NodePos> = {};
      Object.entries(parsed).forEach(([key, value]) => {
        const nodeId = Number(key);
        if (Number.isFinite(nodeId) && value && Number.isFinite(value.x) && Number.isFinite(value.y)) {
          clean[nodeId] = { x: value.x, y: value.y };
        }
      });
      applyOverrides(clean);
    } catch {
      applyOverrides({});
    }
    setSelectedNodeId(null);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [id]);

  useEffect(() => {
    loadMap();
    if (!id) loadMapsList();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [id]);

  const loadMapsList = async () => {
    setLoadingMaps(true);
    setError('');
    try {
      const res = await api.mapsList();
      setMapsList((res.data as any[]) ?? []);
    } catch (err: any) {
      console.error('Failed to load maps list', err);
      setError(err.message || 'Не удалось загрузить список карт');
    } finally {
      setLoadingMaps(false);
    }
  };

  const loadMap = async () => {
    if (!id) {
      setMap(null);
      return;
    }
    setError('');
    try {
      const res = await api.mapGet(Number(id));
      setMap(res.data as any);
    } catch (err: any) {
      console.error('Failed to load map', err);
      setError(err.message || 'Не удалось загрузить карту');
    }
  };

  const createMap = async () => {
    setLoading(true);
    setStatus('');
    setError('');
    try {
      const res = await api.mapCreate(newNodeTitle || 'Новая карта');
      setMap(res.data as any);
      setStatus(`Карта создана: ${(res.data as any).title} (#${(res.data as any).id})`);
      navigate(`/maps/${(res.data as any).id}`);
    } catch (err: any) {
      setError(err.message || 'Не удалось создать карту');
    } finally {
      setLoading(false);
    }
  };

  const validateMap = async () => {
    if (!map?.id) return;
    setError('');
    try {
      const res = await api.mapValidate(map.id);
      setValidation(res.data as any);
      setStatus((res.data as any).valid ? 'Граф валиден!' : 'Проверка графа завершена: есть ошибки');
    } catch (err: any) {
      setError(err.message || 'Не удалось проверить граф');
    }
  };

  const addNode = async () => {
    if (!map?.id) {
      setError('Сначала создайте и откройте карту');
      return;
    }
    setSavingNode(true);
    setStatus('');
    setError('');
    const previousIds = new Set(nodes.map((n) => n.id));
    try {
      const res = await api.mapAddNode(map.id, {
        nodeType: newNodeType,
        taskType: 'SINGLE_CHOICE',
        taskConfig: { question: newNodeTitle || 'Вопрос', options: ['A', 'B', 'C', 'D'], correctAnswer: 'A' },
        difficulty: 1,
        points: 10,
        penaltyConfig: { type: 'retry' },
      });
      const updated = res.data as any;
      setMap(updated);
      const updatedNodes: EditorNode[] = Array.isArray(updated.nodes) ? updated.nodes : [];
      const added =
        updatedNodes.find((n) => !previousIds.has(n.id)) ??
        updatedNodes[updatedNodes.length - 1] ??
        null;
      setStatus(`Узел добавлен: ${newNodeType}${added?.id ? ` #${added.id}` : ''}`);
      if (added?.id != null) setSelectedNodeId(added.id);
      if (added?.id != null && edgeFromId == null) setEdgeFromId(added.id);
      setNewNodeTitle('');
    } catch (err: any) {
      setError(err.message || 'Не удалось добавить узел');
    } finally {
      setSavingNode(false);
    }
  };

  const addEdge = async () => {
    if (!map?.id) return;
    if (edgeFromId == null || edgeToId == null) {
      setError('Выберите начальный и конечный узлы ребра');
      return;
    }
    if (edgeFromId === edgeToId) {
      setError('Нельзя создать ребро из узла в себя');
      return;
    }
    setSavingEdge(true);
    setStatus('');
    setError('');
    try {
      const res = await api.mapAddEdge(map.id, {
        fromNodeId: edgeFromId,
        toNodeId: edgeToId,
        isBlockable: false,
        conditionConfig: {},
      });
      setMap(res.data as any);
      setStatus(`Ребро добавлено: #${edgeFromId} → #${edgeToId}`);
    } catch (err: any) {
      setError(err.message || 'Не удалось добавить ребро');
    } finally {
      setSavingEdge(false);
    }
  };

  const handleNodeClick = (nodeId: number) => {
    // Клик после перетаскивания не должен менять выбор ребра.
    if (suppressClickRef.current) {
      suppressClickRef.current = false;
      return;
    }
    setSelectedNodeId(nodeId);
    setError('');
    if (edgeFromId == null || (edgeFromId != null && edgeToId != null)) {
      setEdgeFromId(nodeId);
      setEdgeToId(null);
      setStatus(`Начало ребра: узел #${nodeId}. Выберите конечный узел.`);
      return;
    }
    if (nodeId === edgeFromId) {
      setError('Конечный узел должен отличаться от начального');
      return;
    }
    setEdgeToId(nodeId);
    setStatus(`Ребро: #${edgeFromId} → #${nodeId}. Нажмите «Добавить ребро».`);
  };

  const deleteSelectedNode = async () => {
    if (!map?.id || selectedNodeId == null || !selectedNode) return;
    const confirmed = window.confirm(
      `Удалить узел #${selectedNode.id} (${selectedNode.nodeType} — ${nodeTitle(selectedNode)})? ` +
        `Связанные рёбра (${selectedNodeEdgeCount}) будут удалены вместе с ним.`
    );
    if (!confirmed) return;
    const deletedId = selectedNodeId;
    setDeletingNode(true);
    setStatus('');
    setError('');
    try {
      await api.mapDeleteNode(map.id, deletedId);
      const nextOverrides = { ...posOverridesRef.current };
      delete nextOverrides[deletedId];
      persistOverrides(nextOverrides);
      if (edgeFromId === deletedId) setEdgeFromId(null);
      if (edgeToId === deletedId) setEdgeToId(null);
      setSelectedNodeId(null);
      await loadMap();
      setStatus(`Узел #${deletedId} удалён вместе со связанными рёбрами.`);
    } catch (err: any) {
      setError(err.message || 'Не удалось удалить узел');
    } finally {
      setDeletingNode(false);
    }
  };

  const resetLayout = () => {
    persistOverrides({});
    if (id) {
      try {
        localStorage.removeItem(positionsStorageKey(id));
      } catch {
        // ignore
      }
    }
    setStatus('Раскладка сброшена к автоматической.');
  };

  // Перевод клиентских координат в координаты viewBox (точно, с учётом масштаба SVG).
  const clientToSvg = (clientX: number, clientY: number): NodePos | null => {
    const svg = svgRef.current;
    if (!svg) return null;
    const ctm = svg.getScreenCTM();
    if (!ctm) return null;
    const point = svg.createSVGPoint();
    point.x = clientX;
    point.y = clientY;
    const result = point.matrixTransform(ctm.inverse());
    return { x: result.x, y: result.y };
  };

  const handleNodePointerDown = (
    e: { clientX: number; clientY: number; preventDefault: () => void },
    node: EditorNode
  ) => {
    const pos = layout.positions.get(node.id);
    const start = clientToSvg(e.clientX, e.clientY);
    if (!pos || !start) return;
    e.preventDefault();
    dragRef.current = {
      nodeId: node.id,
      startSvgX: start.x,
      startSvgY: start.y,
      origX: pos.x,
      origY: pos.y,
      moved: false,
    };
    setDraggingId(node.id);

    const onMove = (ev: PointerEvent) => {
      const drag = dragRef.current;
      if (!drag) return;
      const current = clientToSvg(ev.clientX, ev.clientY);
      if (!current) return;
      const dx = current.x - drag.startSvgX;
      const dy = current.y - drag.startSvgY;
      if (Math.abs(dx) + Math.abs(dy) > 3) drag.moved = true;
      if (!drag.moved) return;
      applyOverrides({
        ...posOverridesRef.current,
        [drag.nodeId]: { x: Math.max(0, drag.origX + dx), y: Math.max(0, drag.origY + dy) },
      });
    };

    const onUp = () => {
      window.removeEventListener('pointermove', onMove);
      window.removeEventListener('pointerup', onUp);
      const drag = dragRef.current;
      dragRef.current = null;
      setDraggingId(null);
      if (drag?.moved) {
        suppressClickRef.current = true;
        // Сохраняем итоговые позиции (в ref уже актуальное значение после onMove).
        persistOverrides({ ...posOverridesRef.current });
      }
    };

    window.addEventListener('pointermove', onMove);
    window.addEventListener('pointerup', onUp);
  };

  if (!user) return <div className="p-4">Загрузка...</div>;

  if (!map) {
    return (
      <div className="p-6">
        <h1 className="text-2xl font-bold mb-4">Конструктор маршрутных карт</h1>
        {error && <div className="mb-4 p-3 rounded-md bg-red-50 text-red-700 border border-red-200">{error}</div>}
        <button
          onClick={createMap}
          disabled={loading}
          className="bg-blue-600 hover:bg-blue-700 disabled:bg-blue-300 text-white px-4 py-2 rounded-md"
        >
          {loading ? 'Создание...' : 'Создать карту'}
        </button>

        <h2 className="text-lg font-bold mt-8 mb-3">Существующие карты</h2>
        {loadingMaps ? (
          <p className="text-gray-500">Загрузка списка карт...</p>
        ) : mapsList.length === 0 ? (
          <p className="text-gray-500">Карт пока нет. Создайте первую карту кнопкой выше.</p>
        ) : (
          <div className="space-y-2 max-w-2xl">
            {mapsList.map((m: any) => (
              <div
                key={m.id}
                className="flex items-center justify-between p-3 border rounded bg-white"
              >
                <div>
                  <span className="font-semibold">{m.title}</span>{' '}
                  <span className="text-gray-500 text-sm">
                    #{m.id} | узлов: {(m.nodes ?? []).length} | рёбер: {(m.edges ?? []).length} | валидна:{' '}
                    {m.isValid ? 'Да' : 'Нет'}
                  </span>
                </div>
                <button
                  onClick={() => navigate(`/maps/${m.id}`)}
                  className="bg-gray-800 hover:bg-gray-700 text-white px-3 py-1 rounded-md text-sm"
                >
                  Открыть
                </button>
              </div>
            ))}
          </div>
        )}
      </div>
    );
  }

  return (
    <div className="p-6">
      <div className="flex justify-between items-center mb-6">
        <div>
          <h1 className="text-2xl font-bold">Карта: {map.title}</h1>
          <p className="text-gray-600">ID: {map.id} | Валидна: {map.isValid ? 'Да' : 'Нет'}</p>
        </div>
        <div className="flex gap-2">
          <button
            onClick={() => navigate('/maps')}
            className="bg-gray-200 hover:bg-gray-300 text-gray-800 px-4 py-2 rounded-md"
          >
            ← К списку карт
          </button>
          <button
            onClick={validateMap}
            className="bg-green-600 hover:bg-green-700 text-white px-4 py-2 rounded-md"
          >
            Проверить граф
          </button>
        </div>
      </div>

      {status && (
        <div className="mb-4 p-3 rounded-md bg-green-50 text-green-800 border border-green-200">{status}</div>
      )}
      {error && (
        <div className="mb-4 p-3 rounded-md bg-red-50 text-red-700 border border-red-200">{error}</div>
      )}

      {validation && (
        <div className={`mb-6 p-4 rounded-md ${validation.valid ? 'bg-green-50 border border-green-200' : 'bg-red-50 border border-red-200'}`}>
          {validation.valid ? '✓ Граф валиден' : '✗ Ошибки графа:'}
          <ul className="mt-2 text-sm">
            {validation.errors.map((e: string) => (
              <li key={e}>• {e}</li>
            ))}
          </ul>
        </div>
      )}

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6">
        <div className="lg:col-span-3">
          <h2 className="text-lg font-bold mb-4">Панель узлов</h2>
          <div className="space-y-2">
            {NODE_TYPES.map((type) => (
              <button
                key={type.value}
                type="button"
                onClick={() => setNewNodeType(type.value)}
                className={`w-full text-left p-3 border rounded ${
                  newNodeType === type.value
                    ? 'border-blue-600 bg-blue-100 font-semibold text-blue-900'
                    : 'border-gray-300 bg-white hover:bg-gray-50'
                }`}
              >
                {type.label}
                {newNodeType === type.value ? ' ✓' : ''}
              </button>
            ))}
          </div>
          <div className="mt-6">
            <label className="block text-sm font-medium mb-1">Название этапа / вопрос</label>
            <input
              value={newNodeTitle}
              onChange={(e) => setNewNodeTitle(e.target.value)}
              className="w-full px-2 py-1 border rounded"
              placeholder="Название..."
            />
          </div>
          <button
            onClick={addNode}
            disabled={savingNode}
            className="w-full mt-4 bg-blue-600 hover:bg-blue-700 disabled:bg-blue-300 text-white py-2 rounded-md"
          >
            {savingNode ? 'Добавление узла...' : 'Добавить узел'}
          </button>

          {selectedNode && (
            <div className="mt-6 p-3 border rounded bg-white">
              <div className="font-semibold text-sm mb-1">Выбранный узел</div>
              <div className="text-sm text-gray-700">
                #{selectedNode.id} {selectedNode.nodeType} — {nodeTitle(selectedNode)}
              </div>
              <div className="text-xs text-gray-500 mt-1">
                Связанных рёбер: {selectedNodeEdgeCount}. Перетащите узел мышью, чтобы изменить расположение.
              </div>
              <button
                onClick={deleteSelectedNode}
                disabled={deletingNode}
                className="w-full mt-3 bg-red-600 hover:bg-red-700 disabled:bg-red-300 text-white py-2 rounded-md"
              >
                {deletingNode ? 'Удаление узла...' : 'Удалить узел'}
              </button>
            </div>
          )}

          <h2 className="text-lg font-bold mt-8 mb-4">Ребро</h2>
          <div className="space-y-3">
            <div>
              <label className="block text-sm font-medium mb-1">От узла</label>
              <select
                value={edgeFromId ?? ''}
                onChange={(e) => setEdgeFromId(e.target.value ? Number(e.target.value) : null)}
                className="w-full px-2 py-1 border rounded"
              >
                <option value="">Выберите узел</option>
                {nodes.map((node) => (
                  <option key={node.id} value={node.id}>
                    #{node.id} {node.nodeType} — {nodeTitle(node)}
                  </option>
                ))}
              </select>
            </div>
            <div>
              <label className="block text-sm font-medium mb-1">К узлу</label>
              <select
                value={edgeToId ?? ''}
                onChange={(e) => setEdgeToId(e.target.value ? Number(e.target.value) : null)}
                className="w-full px-2 py-1 border rounded"
              >
                <option value="">Выберите узел</option>
                {nodes.map((node) => (
                  <option key={node.id} value={node.id}>
                    #{node.id} {node.nodeType} — {nodeTitle(node)}
                  </option>
                ))}
              </select>
            </div>
            <button
              onClick={addEdge}
              disabled={savingEdge || edgeFromId == null || edgeToId == null || edgeFromId === edgeToId}
              className="w-full bg-gray-800 hover:bg-gray-700 disabled:bg-gray-300 text-white py-2 rounded-md"
            >
              {savingEdge ? 'Добавление ребра...' : 'Добавить ребро'}
            </button>
            <p className="text-xs text-gray-500">
              Подсказка: перетаскивайте узлы мышью по холсту. Клик по узлу выбирает его и задаёт
              начало/конец ребра; для выбранного узла доступна кнопка удаления.
            </p>
          </div>
        </div>

        <div className="lg:col-span-9">
          <div className="flex items-center justify-between mb-2">
            <h2 className="text-lg font-bold">Граф маршрута</h2>
            <button
              onClick={resetLayout}
              disabled={Object.keys(posOverrides).length === 0}
              className="bg-gray-200 hover:bg-gray-300 disabled:bg-gray-100 disabled:text-gray-400 text-gray-800 px-3 py-1 rounded-md text-sm"
            >
              Автораскладка
            </button>
          </div>
          <p className="text-xs text-gray-500 mb-4">
            Узлы можно свободно перетаскивать мышью; положение сохраняется в этом браузере для данной
            карты. Кнопка «Автораскладка» возвращает автоматическое расположение по слоям.
          </p>
          <div className="border rounded bg-white overflow-auto max-h-[640px]">
            {nodes.length === 0 ? (
              <div className="text-gray-400 text-center py-20 px-4">
                Узлов пока нет. Выберите тип узла слева и нажмите «Добавить узел».
              </div>
            ) : (
              <svg
                ref={svgRef}
                viewBox={`0 0 ${layout.width} ${layout.height}`}
                className="min-w-full"
                style={{ minHeight: 320, touchAction: 'none' }}
                role="img"
                aria-label="Граф маршрута"
              >
                <defs>
                  <marker id="edge-arrow" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7" orient="auto-start-reverse">
                    <path d="M 0 0 L 10 5 L 0 10 z" fill="#374151" />
                  </marker>
                </defs>

                {edges.map((edge) => {
                  const from = layout.positions.get(edge.fromNodeId);
                  const to = layout.positions.get(edge.toNodeId);
                  if (!from || !to) return null;
                  const selected = edgeFromId === edge.fromNodeId && edgeToId === edge.toNodeId;
                  return (
                    <g key={edge.id}>
                      <line
                        x1={from.x + 75}
                        y1={from.y + 32}
                        x2={to.x + 75}
                        y2={to.y + 32}
                        stroke={selected ? '#2563eb' : '#374151'}
                        strokeWidth={selected ? 3 : 2}
                        markerEnd="url(#edge-arrow)"
                      />
                      <text x={(from.x + to.x) / 2 + 75} y={(from.y + to.y) / 2 + 24} textAnchor="middle" fontSize="11" fill="#6b7280">
                        #{edge.id}
                      </text>
                    </g>
                  );
                })}

                {nodes.map((node) => {
                  const pos = layout.positions.get(node.id)!;
                  const colors = nodeFill(node.nodeType);
                  const isFrom = edgeFromId === node.id;
                  const isTo = edgeToId === node.id;
                  const isSelected = selectedNodeId === node.id;
                  const isDragging = draggingId === node.id;
                  const title = nodeTitle(node);
                  return (
                    <g
                      key={node.id}
                      onClick={() => handleNodeClick(node.id)}
                      onPointerDown={(e) => handleNodePointerDown(e, node)}
                      className={isDragging ? 'cursor-grabbing' : 'cursor-grab'}
                    >
                      <title>{`#${node.id} ${node.nodeType} — ${title}. Перетащите мышью или кликните.`}</title>
                      <rect
                        x={pos.x}
                        y={pos.y}
                        width={NODE_WIDTH}
                        height={NODE_HEIGHT}
                        rx={12}
                        fill={colors.fill}
                        stroke={isFrom ? '#16a34a' : isTo ? '#9333ea' : isSelected ? '#111827' : colors.stroke}
                        strokeWidth={isFrom || isTo || isSelected ? 4 : 2}
                      />
                      <text x={pos.x + 75} y={pos.y + 22} textAnchor="middle" fontSize="13" fontWeight="700" fill="#111827">
                        #{node.id} {node.nodeType}
                      </text>
                      <text x={pos.x + 75} y={pos.y + 40} textAnchor="middle" fontSize="11" fill="#374151">
                        {title.length > 24 ? `${title.slice(0, 24)}…` : title}
                      </text>
                      <text x={pos.x + 75} y={pos.y + 55} textAnchor="middle" fontSize="11" fill="#6b7280">
                        {node.points ?? 0} б. · сложн. {node.difficulty ?? 1}
                      </text>
                    </g>
                  );
                })}
              </svg>
            )}
          </div>
          <div className="mt-4 text-sm text-gray-500">
            Узлов: {nodes.length} | Рёбер: {edges.length}
            {status ? ` | ${status}` : ''}
          </div>
        </div>
      </div>
    </div>
  );
}
