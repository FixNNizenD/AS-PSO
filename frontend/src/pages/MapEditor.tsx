import { useState, useEffect, useMemo, useRef } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { api } from '../api';
import { useAuthStore } from '../store';

type EditorNode = {
  id: number;
  number?: number;
  title?: string;
  nodeType: string;
  taskType?: string;
  taskConfig?: Record<string, any>;
  difficulty?: number;
  points?: number;
  penaltyConfig?: Record<string, any>;
};

type EditorEdge = {
  id: number;
  fromNodeId: number;
  toNodeId: number;
  isBlockable?: boolean;
  conditionConfig?: Record<string, any>;
};

const NODE_TYPES = [
  { value: 'START', label: 'START — старт' },
  { value: 'TASK', label: 'TASK — задание' },
  { value: 'RESERVE', label: 'RESERVE — резервный/тренировочный' },
  { value: 'FINISH', label: 'FINISH — финиш' },
];

const TASK_TYPES = [
  { value: 'SINGLE_CHOICE', label: 'SINGLE_CHOICE — один из вариантов' },
  { value: 'MULTI_CHOICE', label: 'MULTI_CHOICE — все правильные варианты' },
  { value: 'TEXT', label: 'TEXT — текстовый ответ' },
  { value: 'NUMBER', label: 'NUMBER — числовой ответ' },
];

const PENALTY_TYPES = [
  { value: 'none', label: 'Без штрафа' },
  { value: 'retry', label: 'Retry — повторить попытку' },
  { value: 'score_reduction', label: 'Score reduction — снижение баллов' },
  { value: 'rollback', label: 'Rollback — возврат к чекпоинту' },
  { value: 'block_edge', label: 'Block edge — блокировка ребра' },
  { value: 'fallback', label: 'Fallback — переход на узел' },
];

function nodeTitle(node: EditorNode): string {
  if (typeof node.title === 'string' && node.title.trim()) return node.title;
  const question = node.taskConfig?.question;
  if (typeof question === 'string' && question.trim()) return question;
  return node.taskType || node.nodeType;
}

function nodeQuestion(node: EditorNode): string {
  const question = node.taskConfig?.question;
  return typeof question === 'string' ? question : '';
}

function nodeNumber(node: EditorNode, nodes: EditorNode[]): number {
  if (typeof node.number === 'number') return node.number;
  const index = nodes.findIndex((n) => n.id === node.id);
  return index >= 0 ? index + 1 : node.id;
}

type OptionDraft = { text: string; correct: boolean };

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

function layoutNodes(nodes: EditorNode[], edges: EditorEdge[], overrides: Record<number, { x: number; y: number }> = {}) {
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
  positions.forEach((pos) => {
    width = Math.max(width, pos.x + 150 + 40);
    height = Math.max(height, pos.y + 64 + 40);
  });
  return { positions, width, height };
}

const NODE_WIDTH = 150;
const NODE_HEIGHT = 64;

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
  const [newNodeQuestion, setNewNodeQuestion] = useState('');
  const [newMapTitle, setNewMapTitle] = useState('');
  const [editedMapTitle, setEditedMapTitle] = useState('');
  const [savingMapTitle, setSavingMapTitle] = useState(false);
  const [edgeFromId, setEdgeFromId] = useState<number | null>(null);
  const [edgeToId, setEdgeToId] = useState<number | null>(null);
  const [status, setStatus] = useState('');
  const [error, setError] = useState('');
  const [mapsList, setMapsList] = useState<any[]>([]);
  const [loadingMaps, setLoadingMaps] = useState(false);
  const [selectedNodeId, setSelectedNodeId] = useState<number | null>(null);
  const [selectedEdgeId, setSelectedEdgeId] = useState<number | null>(null);
  const [deletingNode, setDeletingNode] = useState(false);
  const [deletingEdge, setDeletingEdge] = useState(false);
  const [deletingMapId, setDeletingMapId] = useState<number | null>(null);
  const [sessionsList, setSessionsList] = useState<any[]>([]);
  const [loadingSessions, setLoadingSessions] = useState(false);
  const [posOverrides, setPosOverrides] = useState<Record<number, { x: number; y: number }>>({});
  const [draggingId, setDraggingId] = useState<number | null>(null);
  const svgRef = useRef<SVGSVGElement | null>(null);
  const posOverridesRef = useRef<Record<number, { x: number; y: number }>>({});
  const dragRef = useRef<{
    nodeId: number;
    startSvgX: number;
    startSvgY: number;
    origX: number;
    origY: number;
    moved: boolean;
  } | null>(null);
  const suppressClickRef = useRef(false);

  // Node edit form state
  const [editingNodeId, setEditingNodeId] = useState<number | null>(null);
  const [editNodeType, setEditNodeType] = useState('TASK');
  const [editTaskType, setEditTaskType] = useState('SINGLE_CHOICE');
  const [editTitle, setEditTitle] = useState('');
  const [editQuestion, setEditQuestion] = useState('');
  const [editOptions, setEditOptions] = useState<OptionDraft[]>([
    { text: 'A', correct: true },
    { text: 'B', correct: false },
  ]);
  const [editCorrectAnswer, setEditCorrectAnswer] = useState('');
  const [editPoints, setEditPoints] = useState(10);
  const [editDifficulty, setEditDifficulty] = useState(1);
  const [editPenaltyType, setEditPenaltyType] = useState('retry');
  const [editPenaltyReduction, setEditPenaltyReduction] = useState(0);
  const [editPenaltyEdgeId, setEditPenaltyEdgeId] = useState('');
  const [editPenaltyFallbackNodeId, setEditPenaltyFallbackNodeId] = useState('');
  const [savingNodeEdit, setSavingNodeEdit] = useState(false);

  const nodes: EditorNode[] = useMemo(() => (map?.nodes ?? []) as EditorNode[], [map]);
  const edges: EditorEdge[] = useMemo(() => (map?.edges ?? []) as EditorEdge[], [map]);
  const layout = useMemo(() => layoutNodes(nodes, edges, posOverrides), [nodes, edges, posOverrides]);
  const selectedNode = nodes.find((n) => n.id === selectedNodeId) ?? null;
  const selectedEdge = edges.find((e) => e.id === selectedEdgeId) ?? null;
  const selectedNodeEdgeCount = selectedNode
    ? edges.filter((e) => e.fromNodeId === selectedNode.id || e.toNodeId === selectedNode.id).length
    : 0;
  const labelForNode = (node: EditorNode) => `№${nodeNumber(node, nodes)} ${node.nodeType} — ${nodeTitle(node)}`;
  const labelForNodeId = (nodeId: number) => {
    const node = nodes.find((n) => n.id === nodeId);
    return node ? `№${nodeNumber(node, nodes)}` : `#${nodeId}`;
  };

  const positionsStorageKey = (mapId: number | string) => `aspso_node_pos_${mapId}`;

  const applyOverrides = (next: Record<number, { x: number; y: number }>) => {
    posOverridesRef.current = next;
    setPosOverrides(next);
  };

  const persistOverrides = (next: Record<number, { x: number; y: number }>) => {
    applyOverrides(next);
    if (id) {
      try {
        localStorage.setItem(positionsStorageKey(id), JSON.stringify(next));
      } catch {
        // ignore
      }
    }
  };

  useEffect(() => {
    loadMap();
    if (!id) {
      loadMapsList();
      loadSessionsList();
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [id]);

  useEffect(() => {
    if (map?.title) setEditedMapTitle(map.title);
  }, [map?.id, map?.title]);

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

  const loadSessionsList = async () => {
    setLoadingSessions(true);
    setError('');
    try {
      const res = await api.sessionsList();
      setSessionsList((res.data as any[]) ?? []);
    } catch (err: any) {
      console.error('Failed to load sessions list', err);
      setError(err.message || 'Не удалось загрузить список соревнований');
    } finally {
      setLoadingSessions(false);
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
      const res = await api.mapCreate(newMapTitle.trim() || 'Новая карта');
      setMap(res.data as any);
      setStatus(`Карта создана: ${(res.data as any).title} (#${(res.data as any).id})`);
      navigate(`/maps/${(res.data as any).id}`);
    } catch (err: any) {
      setError(err.message || 'Не удалось создать карту');
    } finally {
      setLoading(false);
    }
  };

  const renameMap = async () => {
    if (!map?.id) return;
    const title = editedMapTitle.trim();
    if (!title) {
      setError('Название карты не может быть пустым');
      return;
    }
    setSavingMapTitle(true);
    setError('');
    try {
      const res = await api.mapUpdate(map.id, title);
      setMap(res.data as any);
      setStatus(`Карта переименована: ${title}`);
    } catch (err: any) {
      setError(err.message || 'Не удалось переименовать карту');
    } finally {
      setSavingMapTitle(false);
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

  const deleteMapFromList = async (mapId: number, mapTitle: string) => {
    if (!window.confirm(`Удалить карту "${mapTitle}" (#${mapId})? Вся карта, её узлы и рёбра будут удалены безвозвратно.`)) return;
    setDeletingMapId(mapId);
    setError('');
    try {
      await api.mapDelete(mapId);
      setMapsList((maps) => maps.filter((m: any) => m.id !== mapId));
      setStatus(`Карта "${mapTitle}" удалена`);
    } catch (err: any) {
      setError(err.message || 'Не удалось удалить карту');
    } finally {
      setDeletingMapId(null);
    }
  };

  const sessionAction = async (sessionId: number, action: () => Promise<unknown>, label: string) => {
    setError('');
    try {
      await action();
      await loadSessionsList();
      setStatus(`Соревнование #${sessionId}: ${label} выполнено`);
    } catch (err: any) {
      setError(err.message || `Не удалось выполнить действие "${label}"`);
    }
  };

  const openSession = (sessionId: number) =>
    sessionAction(sessionId, () => api.sessionOpen(sessionId), 'комната открыта');

  const startSession = (sessionId: number) =>
    sessionAction(sessionId, () => api.sessionStart(sessionId), 'сессия запущена');

  const finishSession = (sessionId: number) =>
    sessionAction(sessionId, () => api.sessionFinish(sessionId), 'сессия завершена');

  const deleteSession = (sessionId: number) =>
    sessionAction(sessionId, () => api.sessionDelete(sessionId), 'сессия удалена');

  const sessionStatusLabel = (status: string): string => {
    switch (status) {
      case 'PREPARING': return 'Подготовка';
      case 'WAITING': return 'Открыта для входа';
      case 'ACTIVE': return 'Идёт';
      case 'FINISHED': return 'Завершена';
      case 'CANCELLED': return 'Отменена';
      default: return status;
    }
  };

  const sessionStatusClass = (status: string): string => {
    switch (status) {
      case 'PREPARING': return 'text-gray-600';
      case 'WAITING': return 'text-blue-600';
      case 'ACTIVE': return 'text-green-600';
      case 'FINISHED': return 'text-green-800';
      case 'CANCELLED': return 'text-red-600';
      default: return 'text-gray-600';
    }
  };

  const formatSessionDuration = (sec: unknown): string => {
    const s = Math.max(0, Math.floor(Number(sec ?? 0)));
    const m = Math.floor(s / 60);
    const r = s % 60;
    return m > 0 ? `${m}м ${r}с` : `${r}с`;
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
        title: newNodeTitle.trim() || `Узел ${newNodeType}`,
        nodeType: newNodeType,
        taskType: 'SINGLE_CHOICE',
        taskConfig: { question: newNodeQuestion.trim() || 'Вопрос', options: ['A', 'B', 'C', 'D'], correctAnswer: 'A', correctAnswers: ['A'] },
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
      setStatus(`Узел добавлен: ${added ? `№${nodeNumber(added, updatedNodes)} ${added.nodeType} — ${nodeTitle(added)}` : newNodeType}`);
      if (added?.id != null) setSelectedNodeId(added.id);
      if (added?.id != null && edgeFromId == null) setEdgeFromId(added.id);
      setNewNodeTitle('');
      setNewNodeQuestion('');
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
      setStatus(`Ребро добавлено: ${labelForNodeId(edgeFromId)} → ${labelForNodeId(edgeToId)}`);
      setEdgeFromId(null);
      setEdgeToId(null);
    } catch (err: any) {
      setError(err.message || 'Не удалось добавить ребро');
    } finally {
      setSavingEdge(false);
    }
  };

  const updateNode = async () => {
    if (!map?.id || editingNodeId == null) return;
    setError('');

    const taskConfig: Record<string, any> = {
      question: editQuestion.trim() || 'Вопрос',
    };

    if (editTaskType === 'SINGLE_CHOICE' || editTaskType === 'MULTI_CHOICE') {
      const options = editOptions.map((o) => o.text.trim()).filter(Boolean);
      const correctAnswers = editOptions
        .filter((o) => o.correct && o.text.trim())
        .map((o) => o.text.trim());
      if (options.length === 0) {
        setError('Укажите хотя бы один вариант ответа');
        return;
      }
      if (correctAnswers.length === 0) {
        setError('Отметьте хотя бы один правильный вариант');
        return;
      }
      taskConfig.options = options;
      taskConfig.correctAnswers = correctAnswers;
      taskConfig.correctAnswer = correctAnswers[0];
    } else if (editTaskType === 'TEXT') {
      const correct = editCorrectAnswer.trim();
      if (!correct) {
        setError('Укажите правильный текстовый ответ');
        return;
      }
      taskConfig.correctAnswer = correct;
      taskConfig.correctAnswers = [correct];
    } else if (editTaskType === 'NUMBER') {
      const correctText = editCorrectAnswer.trim().replace(',', '.');
      const correct = Number(correctText);
      if (!correctText || Number.isNaN(correct)) {
        setError('Укажите правильный числовой ответ');
        return;
      }
      taskConfig.correctAnswer = correct;
      taskConfig.correctAnswers = [correct];
    }

    const penaltyConfig: Record<string, any> = { type: editPenaltyType };
    if (editPenaltyType === 'score_reduction') {
      const r = Number(editPenaltyReduction);
      if (!isNaN(r)) penaltyConfig.reduction = r;
    }
    if (editPenaltyType === 'block_edge') {
      const eid = Number(editPenaltyEdgeId);
      if (!isNaN(eid)) penaltyConfig.edgeId = eid;
    }
    if (editPenaltyType === 'fallback') {
      const fid = Number(editPenaltyFallbackNodeId);
      if (!isNaN(fid) && fid > 0) penaltyConfig.fallbackNodeId = fid;
    }

    setSavingNodeEdit(true);
    try {
      const res = await api.mapUpdateNode(map.id, editingNodeId, {
        title: editTitle.trim() || editQuestion.trim() || editNodeType,
        nodeType: editNodeType,
        taskType: editTaskType,
        taskConfig,
        difficulty: editDifficulty,
        points: editPoints,
        penaltyConfig,
      });
      setMap(res.data as any);
      setStatus(`Узел №${nodeNumber(selectedNode ?? { id: editingNodeId, nodeType: editNodeType } as EditorNode, nodes)} обновлён`);
      setEditingNodeId(null);
      setSelectedNodeId(editingNodeId);
    } catch (err: any) {
      setError(err.message || 'Не удалось обновить узел');
    } finally {
      setSavingNodeEdit(false);
    }
  };

  const updateSelectedEdge = async () => {
    if (!map?.id || selectedEdgeId == null) return;
    setSavingEdge(true);
    setError('');
    try {
      const res = await api.mapUpdateEdge(map.id, selectedEdgeId, {
        fromNodeId: edgeFromId != null ? edgeFromId : undefined,
        toNodeId: edgeToId != null ? edgeToId : undefined,
        isBlockable: false,
        conditionConfig: {},
      });
      setMap(res.data as any);
      setStatus(`Ребро #${selectedEdgeId} обновлено`);
    } catch (err: any) {
      setError(err.message || 'Не удалось обновить ребро');
    } finally {
      setSavingEdge(false);
    }
  };

  const deleteSelectedNode = async () => {
    if (!map?.id || selectedNodeId == null || !selectedNode) return;
    const confirmed = window.confirm(
      `Удалить узел №${nodeNumber(selectedNode, nodes)} (${selectedNode.nodeType} — ${nodeTitle(selectedNode)})? ` +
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
      setEditingNodeId(null);
      await loadMap();
      setStatus(`Узел №${nodeNumber(selectedNode, nodes)} удалён вместе со связанными рёбрами.`);
    } catch (err: any) {
      setError(err.message || 'Не удалось удалить узел');
    } finally {
      setDeletingNode(false);
    }
  };

  const deleteSelectedEdge = async () => {
    if (!map?.id || selectedEdgeId == null) return;
    if (!window.confirm(`Удалить ребро #${selectedEdgeId}?`)) return;
    setDeletingEdge(true);
    setError('');
    try {
      await api.mapDeleteEdge(map.id, selectedEdgeId);
      await loadMap();
      setSelectedEdgeId(null);
      setEdgeFromId(null);
      setEdgeToId(null);
      setStatus(`Ребро #${selectedEdgeId} удалено`);
    } catch (err: any) {
      setError(err.message || 'Не удалось удалить ребро');
    } finally {
      setDeletingEdge(false);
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

  const createSession = async () => {
    if (!map?.id) return;
    navigate(`/sessions/create`);
  };

  const handleNodeClick = (nodeId: number) => {
    if (suppressClickRef.current) {
      suppressClickRef.current = false;
      return;
    }
    setSelectedEdgeId(null);
    setEdgeFromId(null);
    setEdgeToId(null);
    setSelectedNodeId(nodeId);
    setEditingNodeId(nodeId);
    const node = nodes.find((n) => n.id === nodeId);
    if (node) loadNodeIntoEditor(node);
    setError('');
    setStatus(node ? `Выбран узел ${labelForNode(node)}. Редактируйте параметры слева и нажмите «Сохранить узел».` : '');
  };

  const handleEdgeClick = (edgeId: number) => {
    setSelectedEdgeId(edgeId);
    setSelectedNodeId(null);
    setEditingNodeId(null);
    const edge = edges.find((e) => e.id === edgeId);
    if (edge) {
      setEdgeFromId(edge.fromNodeId);
      setEdgeToId(edge.toNodeId);
      setStatus(`Выбрано ребро #${edgeId}: ${labelForNodeId(edge.fromNodeId)} → ${labelForNodeId(edge.toNodeId)}`);
    }
  };

  const loadNodeIntoEditor = (node: EditorNode) => {
    setEditNodeType(node.nodeType);
    setEditTaskType(node.taskType || 'SINGLE_CHOICE');
    const cfg = node.taskConfig || {};
    setEditTitle(typeof node.title === 'string' && node.title.trim() ? node.title : nodeQuestion(node));
    setEditQuestion(nodeQuestion(node));

    const correctSet = new Set<string>();
    if (Array.isArray(cfg.correctAnswers)) {
      cfg.correctAnswers.forEach((value: unknown) => correctSet.add(String(value).trim()));
    }
    if (cfg.correctAnswer !== undefined && cfg.correctAnswer !== null && String(cfg.correctAnswer).trim()) {
      correctSet.add(String(cfg.correctAnswer).trim());
    }

    if (Array.isArray(cfg.options)) {
      setEditOptions(cfg.options.map((option: unknown) => {
        const text = String(option);
        return { text, correct: correctSet.has(text.trim()) };
      }));
    } else {
      setEditOptions([
        { text: 'A', correct: correctSet.has('A') },
        { text: 'B', correct: correctSet.has('B') },
      ]);
    }
    setEditCorrectAnswer([...correctSet][0] ?? '');
    setEditPoints(node.points ?? 10);
    setEditDifficulty(node.difficulty ?? 1);
    const pen = node.penaltyConfig || {};
    setEditPenaltyType(typeof pen.type === 'string' ? pen.type : 'retry');
    setEditPenaltyReduction(typeof pen.reduction === 'number' ? pen.reduction : 0);
    setEditPenaltyEdgeId(typeof pen.edgeId === 'number' ? String(pen.edgeId) : '');
    setEditPenaltyFallbackNodeId(typeof pen.fallbackNodeId === 'number' ? String(pen.fallbackNodeId) : '');
  };

  const clientToSvg = (clientX: number, clientY: number): { x: number; y: number } | null => {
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
        <div className="flex gap-2 items-center mb-6">
          <input
            value={newMapTitle}
            onChange={(e) => setNewMapTitle(e.target.value)}
            className="px-3 py-2 border rounded-md min-w-[280px]"
            placeholder="Название новой карты"
          />
          <button
            onClick={createMap}
            disabled={loading}
            className="bg-blue-600 hover:bg-blue-700 disabled:bg-blue-300 text-white px-4 py-2 rounded-md"
          >
            {loading ? 'Создание...' : 'Создать карту'}
          </button>
        </div>

        <h2 className="text-lg font-bold mt-8 mb-3">Существующие карты</h2>
        {loadingMaps ? (
          <p className="text-gray-500">Загрузка списка карт...</p>
        ) : mapsList.length === 0 ? (
          <p className="text-gray-500">Карт пока нет. Создайте первую карту кнопкой выше.</p>
        ) : (
          <div className="space-y-8 max-w-2xl">
            <div className="space-y-2">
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
                <div className="flex gap-1">
                  <button
                    onClick={() => navigate(`/maps/${m.id}`)}
                    className="bg-gray-800 hover:bg-gray-700 text-white px-3 py-1 rounded-md text-sm"
                  >
                    Открыть
                  </button>
                  <button
                    onClick={() => deleteMapFromList(m.id, m.title)}
                    disabled={deletingMapId === m.id}
                    className="bg-red-600 hover:bg-red-700 disabled:bg-red-300 text-white px-3 py-1 rounded-md text-sm"
                  >
                    {deletingMapId === m.id ? 'Удаление...' : 'Удалить'}
                  </button>
                </div>
              </div>
            ))}
          </div>

          <h2 className="text-lg font-bold mt-8 mb-3">Мои соревнования</h2>
          {loadingSessions ? (
            <p className="text-gray-500">Загрузка списка соревнований...</p>
          ) : sessionsList.length === 0 ? (
            <p className="text-gray-500">Соревнований пока нет. Создайте карту и запустите на ней сессию.</p>
          ) : (
            <div className="space-y-2 max-w-2xl">
              {sessionsList.map((s) => {
                const mapTitle = mapsList.find((mm: any) => mm.id === s.mapId)?.title || `Карта #${s.mapId}`;
                const openable = s.status === 'PREPARING';
                const startable = s.status === 'WAITING';
                const finishable = s.status === 'PREPARING' || s.status === 'WAITING' || s.status === 'ACTIVE';
                return (
                  <div key={s.id} className="flex items-center justify-between p-3 border rounded bg-white">
                    <div>
                      <span className="font-semibold">Соревнование #{s.id}</span>{' '}
                      <span className="text-gray-500 text-sm">
                        карта: {mapTitle} | код комнаты: {s.roomCode} | длительность: {formatSessionDuration(s.durationSec)}
                      </span>
                      <br />
                      <span className={`text-xs font-semibold ${sessionStatusClass(s.status)}`}>
                        Статус: {sessionStatusLabel(s.status)}
                      </span>
                    </div>
                    <div className="flex gap-1 flex-wrap">
                      {openable && (
                        <button
                          onClick={() => openSession(s.id)}
                          className="bg-blue-600 hover:bg-blue-700 text-white px-3 py-1 rounded-md text-sm"
                        >
                          Открыть комнату
                        </button>
                      )}
                      {startable && (
                        <button
                          onClick={() => startSession(s.id)}
                          className="bg-green-600 hover:bg-green-700 text-white px-3 py-1 rounded-md text-sm"
                        >
                          Запустить сессию
                        </button>
                      )}
                      {finishable && (
                        <button
                          onClick={() => finishSession(s.id)}
                          className="bg-red-600 hover:bg-red-700 text-white px-3 py-1 rounded-md text-sm"
                        >
                          Завершить сессию
                        </button>
                      )}
                      <button
                        onClick={() => navigate(`/sessions/${s.id}/monitor`)}
                        className="bg-gray-800 hover:bg-gray-700 text-white px-3 py-1 rounded-md text-sm"
                      >
                        Мониторинг
                      </button>
                      {(s.status === 'FINISHED' || s.status === 'CANCELLED') && (
                        <button
                          onClick={() => {
                            if (!window.confirm(`Удалить соревнование #${s.id}? Участники и их результаты будут удалены безвозвратно.`)) return;
                            deleteSession(s.id);
                          }}
                          className="bg-gray-500 hover:bg-gray-600 text-white px-3 py-1 rounded-md text-sm"
                        >
                          Удалить соревнование
                        </button>
                      )}
                    </div>
                  </div>
                );
              })}
            </div>
            )}
          </div>
        )}
      </div>
    );
  }

  return (
    <div className="p-6">
      <div className="flex justify-between items-center mb-6">
        <div>
          <h1 className="text-2xl font-bold mb-2">Карта: {map.title}</h1>
          <div className="flex gap-2 items-center">
            <input
              value={editedMapTitle}
              onChange={(e) => setEditedMapTitle(e.target.value)}
              className="px-3 py-1 border rounded-md"
              aria-label="Новое название карты"
            />
            <button
              onClick={renameMap}
              disabled={savingMapTitle || !editedMapTitle.trim() || editedMapTitle.trim() === map.title}
              className="bg-gray-800 hover:bg-gray-700 disabled:bg-gray-300 text-white px-3 py-1 rounded-md text-sm"
            >
              {savingMapTitle ? 'Сохранение...' : 'Переименовать'}
            </button>
          </div>
          <p className="text-gray-600 mt-1">ID: {map.id} | Валидна: {map.isValid ? 'Да' : 'Нет'}</p>
        </div>
        <div className="flex gap-2">
          <button
            onClick={() => navigate('/maps')}
            className="bg-gray-200 hover:bg-gray-300 text-gray-800 px-4 py-2 rounded-md"
          >
            ← К списку карт
          </button>
          <button
            onClick={createSession}
            className="bg-blue-600 hover:bg-blue-700 text-white px-4 py-2 rounded-md"
          >
            Создать сессию на этой карте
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
          <div className="mt-6 space-y-3">
            <div>
              <label className="block text-sm font-medium mb-1">Название узла</label>
              <input
                value={newNodeTitle}
                onChange={(e) => setNewNodeTitle(e.target.value)}
                className="w-full px-2 py-1 border rounded"
                placeholder="Например: Первый вопрос"
              />
            </div>
            <div>
              <label className="block text-sm font-medium mb-1">Вопрос задания</label>
              <input
                value={newNodeQuestion}
                onChange={(e) => setNewNodeQuestion(e.target.value)}
                className="w-full px-2 py-1 border rounded"
                placeholder="Текст вопроса для участника"
              />
            </div>
          </div>
          <button
            onClick={addNode}
            disabled={savingNode}
            className="w-full mt-4 bg-blue-600 hover:bg-blue-700 disabled:bg-blue-300 text-white py-2 rounded-md"
          >
            {savingNode ? 'Добавление узла...' : 'Добавить узел'}
          </button>

          {selectedNode && (
            <div className="mt-8 p-3 border rounded bg-white">
              <h3 className="text-sm font-bold mb-3 text-gray-700">Редактировать узел №{nodeNumber(selectedNode, nodes)}: {nodeTitle(selectedNode)}</h3>
              <div className="space-y-3">
                <div>
                  <label className="block text-xs font-medium text-gray-600 mb-1">Название узла</label>
                  <input
                    value={editTitle}
                    onChange={(e) => setEditTitle(e.target.value)}
                    className="w-full px-2 py-1 border rounded text-sm"
                    placeholder="Название, видимое на графе"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-gray-600 mb-1">Тип узла</label>
                  <select
                    value={editNodeType}
                    onChange={(e) => {
                      setEditNodeType(e.target.value);
                      if (selectedNodeId != null) setEditingNodeId(selectedNodeId);
                    }}
                    className="w-full px-2 py-1 border rounded text-sm"
                  >
                    {NODE_TYPES.map((t) => (
                      <option key={t.value} value={t.value}>{t.label}</option>
                    ))}
                  </select>
                </div>
                <div>
                  <label className="block text-xs font-medium text-gray-600 mb-1">Тип задания</label>
                  <select
                    value={editTaskType}
                    onChange={(e) => setEditTaskType(e.target.value)}
                    className="w-full px-2 py-1 border rounded text-sm"
                  >
                    {TASK_TYPES.map((t) => (
                      <option key={t.value} value={t.value}>{t.label}</option>
                    ))}
                  </select>
                </div>
                <div>
                  <label className="block text-xs font-medium text-gray-600 mb-1">Вопрос</label>
                  <input
                    value={editQuestion}
                    onChange={(e) => setEditQuestion(e.target.value)}
                    className="w-full px-2 py-1 border rounded text-sm"
                    placeholder="Текст вопроса"
                  />
                </div>
                {(editTaskType === 'SINGLE_CHOICE' || editTaskType === 'MULTI_CHOICE') && (
                  <>
                    <div>
                      <label className="block text-xs font-medium text-gray-600 mb-1">Варианты ответов</label>
                      <div className="space-y-2">
                        {editOptions.map((option, index) => (
                          <div key={index} className="flex items-center gap-2">
                            <input
                              value={option.text}
                              onChange={(e) => setEditOptions((prev) => prev.map((item, i) => i === index ? { ...item, text: e.target.value } : item))}
                              className="flex-1 px-2 py-1 border rounded text-sm"
                              placeholder={`Вариант ${index + 1}`}
                            />
                            <label className="flex items-center gap-1 text-xs text-gray-700 whitespace-nowrap">
                              <input
                                type="checkbox"
                                checked={option.correct}
                                onChange={(e) => setEditOptions((prev) => prev.map((item, i) => i === index ? { ...item, correct: e.target.checked } : item))}
                              />
                              верный
                            </label>
                            <button
                              type="button"
                              onClick={() => setEditOptions((prev) => prev.filter((_, i) => i !== index))}
                              className="px-2 py-1 border rounded text-red-600 hover:bg-red-50"
                              title="Удалить вариант"
                            >
                              ×
                            </button>
                          </div>
                        ))}
                      </div>
                      <button
                        type="button"
                        onClick={() => setEditOptions((prev) => [...prev, { text: '', correct: false }])}
                        className="mt-2 px-2 py-1 border rounded text-xs bg-gray-50 hover:bg-gray-100"
                      >
                        Добавить вариант
                      </button>
                      <p className="text-[11px] text-gray-500 mt-1">
                        {editTaskType === 'SINGLE_CHOICE'
                          ? 'Можно отметить несколько правильных вариантов: участнику достаточно выбрать один из них.'
                          : 'Участник должен отметить все правильные варианты.'}
                      </p>
                    </div>
                  </>
                )}
                {(editTaskType === 'TEXT' || editTaskType === 'NUMBER') && (
                  <div>
                    <label className="block text-xs font-medium text-gray-600 mb-1">
                      Правильный ответ{editTaskType === 'NUMBER' ? ' (число)' : ''}
                    </label>
                    <input
                      type={editTaskType === 'NUMBER' ? 'number' : 'text'}
                      value={editCorrectAnswer}
                      onChange={(e) => setEditCorrectAnswer(e.target.value)}
                      className="w-full px-2 py-1 border rounded text-sm"
                      placeholder={editTaskType === 'NUMBER' ? 'Например: 42' : 'Ожидаемый текст'}
                    />
                  </div>
                )}
                <div className="grid grid-cols-2 gap-2">
                  <div>
                    <label className="block text-xs font-medium text-gray-600 mb-1">Баллы</label>
                    <input
                      type="number"
                      value={editPoints}
                      onChange={(e) => setEditPoints(Number(e.target.value) || 0)}
                      className="w-full px-2 py-1 border rounded text-sm"
                    />
                  </div>
                  <div>
                    <label className="block text-xs font-medium text-gray-600 mb-1">Сложность (1-5)</label>
                    <input
                      type="number"
                      min="1"
                      max="5"
                      value={editDifficulty}
                      onChange={(e) => setEditDifficulty(Number(e.target.value) || 1)}
                      className="w-full px-2 py-1 border rounded text-sm"
                    />
                  </div>
                </div>
                <div>
                  <label className="block text-xs font-medium text-gray-600 mb-1">Штраф</label>
                  <select
                    value={editPenaltyType}
                    onChange={(e) => setEditPenaltyType(e.target.value)}
                    className="w-full px-2 py-1 border rounded text-sm"
                  >
                    {PENALTY_TYPES.map((t) => (
                      <option key={t.value} value={t.value}>{t.label}</option>
                    ))}
                  </select>
                </div>
                {editPenaltyType === 'score_reduction' && (
                  <div>
                    <label className="block text-xs font-medium text-gray-600 mb-1">Снижение баллов</label>
                    <input
                      type="number"
                      value={editPenaltyReduction}
                      onChange={(e) => setEditPenaltyReduction(Number(e.target.value) || 0)}
                      className="w-full px-2 py-1 border rounded text-sm"
                    />
                  </div>
                )}
                {editPenaltyType === 'block_edge' && (
                  <div>
                    <label className="block text-xs font-medium text-gray-600 mb-1">Ребро для блокировки</label>
                    <select
                      value={editPenaltyEdgeId}
                      onChange={(e) => setEditPenaltyEdgeId(e.target.value)}
                      className="w-full px-2 py-1 border rounded text-sm"
                    >
                      <option value="">Выберите ребро</option>
                      {edges.map((edge) => (
                        <option key={edge.id} value={edge.id}>
                          Ребро #{edge.id}: {labelForNodeId(edge.fromNodeId)} → {labelForNodeId(edge.toNodeId)}
                        </option>
                      ))}
                    </select>
                  </div>
                )}
                {editPenaltyType === 'fallback' && (
                  <div>
                    <label className="block text-xs font-medium text-gray-600 mb-1">Резервный узел</label>
                    <select
                      value={editPenaltyFallbackNodeId}
                      onChange={(e) => setEditPenaltyFallbackNodeId(e.target.value)}
                      className="w-full px-2 py-1 border rounded text-sm"
                    >
                      <option value="">Выберите узел</option>
                      {nodes.map((node) => (
                        <option key={node.id} value={node.id}>{labelForNode(node)}</option>
                      ))}
                    </select>
                  </div>
                )}
                <button
                  onClick={updateNode}
                  disabled={savingNodeEdit}
                  className="w-full mt-3 bg-blue-600 hover:bg-blue-700 disabled:bg-blue-300 text-white py-2 rounded-md text-sm"
                >
                  {savingNodeEdit ? 'Сохранение...' : 'Сохранить узел'}
                </button>
                <button
                  onClick={deleteSelectedNode}
                  disabled={deletingNode}
                  className="w-full mt-2 bg-red-600 hover:bg-red-700 disabled:bg-red-300 text-white py-2 rounded-md text-sm"
                >
                  {deletingNode ? 'Удаление...' : 'Удалить узел'}
                </button>
              </div>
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
                    {labelForNode(node)}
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
                    {labelForNode(node)}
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
              Подсказка: кликните узел на холсте как начало ребра, затем второй узел — как конец.
            </p>
          </div>

          {selectedEdge && (
            <div className="mt-6 p-3 border rounded bg-white">
              <h3 className="text-sm font-bold mb-3 text-gray-700">Редактировать ребро #{selectedEdge.id}</h3>
              <div className="space-y-3">
                <div>
                  <label className="block text-xs font-medium text-gray-600 mb-1">От узла</label>
                  <select
                    value={edgeFromId ?? ''}
                    onChange={(e) => setEdgeFromId(e.target.value ? Number(e.target.value) : null)}
                    className="w-full px-2 py-1 border rounded text-sm"
                  >
                    <option value="">Выберите узел</option>
                    {nodes.map((node) => (
                      <option key={node.id} value={node.id}>
                        {labelForNode(node)}
                      </option>
                    ))}
                  </select>
                </div>
                <div>
                  <label className="block text-xs font-medium text-gray-600 mb-1">К узлу</label>
                  <select
                    value={edgeToId ?? ''}
                    onChange={(e) => setEdgeToId(e.target.value ? Number(e.target.value) : null)}
                    className="w-full px-2 py-1 border rounded text-sm"
                  >
                    <option value="">Выберите узел</option>
                    {nodes.map((node) => (
                      <option key={node.id} value={node.id}>
                        {labelForNode(node)}
                      </option>
                    ))}
                  </select>
                </div>
                <button
                  onClick={updateSelectedEdge}
                  disabled={savingEdge || edgeFromId == null || edgeToId == null}
                  className="w-full bg-blue-600 hover:bg-blue-700 disabled:bg-blue-300 text-white py-2 rounded-md text-sm"
                >
                  {savingEdge ? 'Обновление...' : 'Обновить ребро'}
                </button>
                <button
                  onClick={deleteSelectedEdge}
                  disabled={deletingEdge}
                  className="w-full mt-2 bg-red-600 hover:bg-red-700 disabled:bg-red-300 text-white py-2 rounded-md text-sm"
                >
                  {deletingEdge ? 'Удаление...' : 'Удалить ребро'}
                </button>
              </div>
            </div>
          )}

          <p className="text-xs text-gray-500 mt-6">
            Перетаскивайте узлы мышью по холсту. Клик по узлу — выбор и редактирование. Клик по ребру — выбор ребра.
          </p>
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
                  const selected = selectedEdgeId === edge.id;
                  const stroke = selected ? '#2563eb' : edge.isBlockable ? '#6b7280' : '#9ca3af';
                  return (
                    <g key={edge.id} onClick={() => handleEdgeClick(edge.id)} style={{ cursor: 'pointer' }}>
                      <line
                        x1={from.x + NODE_WIDTH / 2}
                        y1={from.y + NODE_HEIGHT / 2}
                        x2={to.x + NODE_WIDTH / 2}
                        y2={to.y + NODE_HEIGHT / 2}
                        stroke={stroke}
                        strokeWidth={selected ? 3 : 2}
                        markerEnd="url(#edge-arrow)"
                      />
                      <text
                        x={(from.x + to.x) / 2 + NODE_WIDTH / 2}
                        y={(from.y + to.y) / 2 + NODE_HEIGHT / 2 - 6}
                        textAnchor="middle"
                        fontSize="10"
                        fill={selected ? '#2563eb' : '#6b7280'}
                        fontWeight={selected ? '700' : '400'}
                      >
                        {labelForNodeId(edge.fromNodeId)} → {labelForNodeId(edge.toNodeId)}
                      </text>
                    </g>
                  );
                })}

                {nodes.map((node) => {
                  const pos = layout.positions.get(node.id)!;
                  const colors = nodeFill(node.nodeType);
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
                      <title>{`№${nodeNumber(node, nodes)} ${node.nodeType} — ${title}. Перетащите мышью или кликните.`}</title>
                      <rect
                        x={pos.x}
                        y={pos.y}
                        width={NODE_WIDTH}
                        height={NODE_HEIGHT}
                        rx={12}
                        fill={colors.fill}
                        stroke={isSelected ? '#111827' : colors.stroke}
                        strokeWidth={isSelected || isDragging ? 4 : 2}
                      />
                      <text x={pos.x + NODE_WIDTH / 2} y={pos.y + 20} textAnchor="middle" fontSize="13" fontWeight="700" fill="#111827">
                        №{nodeNumber(node, nodes)} {node.nodeType}
                      </text>
                      <text x={pos.x + NODE_WIDTH / 2} y={pos.y + 36} textAnchor="middle" fontSize="11" fill="#374151">
                        {title.length > 22 ? `${title.slice(0, 22)}…` : title}
                      </text>
                      <text x={pos.x + NODE_WIDTH / 2} y={pos.y + 52} textAnchor="middle" fontSize="10" fill="#6b7280">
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
