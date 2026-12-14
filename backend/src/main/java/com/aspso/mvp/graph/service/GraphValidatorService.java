package com.aspso.mvp.graph.service;

import com.aspso.mvp.graph.dto.GraphValidationRequest;
import com.aspso.mvp.graph.dto.GraphValidationResult;
import com.aspso.mvp.maps.entity.MapEdge;
import com.aspso.mvp.maps.entity.MapNode;
import com.aspso.mvp.maps.repository.MapEdgeRepository;
import com.aspso.mvp.maps.repository.MapNodeRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class GraphValidatorService {

    private final MapNodeRepository mapNodeRepository;
    private final MapEdgeRepository mapEdgeRepository;

    public GraphValidatorService(MapNodeRepository mapNodeRepository, MapEdgeRepository mapEdgeRepository) {
        this.mapNodeRepository = mapNodeRepository;
        this.mapEdgeRepository = mapEdgeRepository;
    }

    @Transactional(readOnly = true)
    public GraphValidationResult validate(Long mapId) {
        List<String> errors = new ArrayList<>();
        List<MapNode> nodes = mapNodeRepository.findByMapMapId(mapId);
        List<MapEdge> edges = mapEdgeRepository.findByMapMapId(mapId);

        if (nodes.isEmpty()) {
            errors.add("Карта не содержит узлов");
            return new GraphValidationResult(false, errors);
        }

        // 1. Ровно один START и один FINISH
        long startCount = nodes.stream().filter(n -> "START".equals(n.getNodeType())).count();
        long finishCount = nodes.stream().filter(n -> "FINISH".equals(n.getNodeType())).count();

        if (startCount != 1) {
            errors.add("Должен быть ровно один узел START (найдено: " + startCount + ")");
        }
        if (finishCount != 1) {
            errors.add("Должен быть ровно один узел FINISH (найдено: " + finishCount + ")");
        }

        // 2. Все рёбра ссылаются на существующие узлы
        Set<Long> nodeIds = nodes.stream().map(MapNode::getNodeId).collect(Collectors.toSet());
        for (MapEdge edge : edges) {
            if (!nodeIds.contains(edge.getFromNodeId())) {
                errors.add("Ребро " + edge.getEdgeId() + " ссылается на несуществующий исходный узел " + edge.getFromNodeId());
            }
            if (!nodeIds.contains(edge.getToNodeId())) {
                errors.add("Ребро " + edge.getEdgeId() + " ссылается на несуществующий конечный узел " + edge.getToNodeId());
            }
        }

        // 3. Нет самоссылок
        for (MapEdge edge : edges) {
            if (edge.getFromNodeId().equals(edge.getToNodeId())) {
                errors.add("Ребро " + edge.getEdgeId() + " является самоссылкой на узел " + edge.getFromNodeId());
            }
        }

        // 4. Нет циклов (DAG)
        if (hasCycle(nodes, edges)) {
            errors.add("Граф содержит циклы — недопустимо для DAG");
        }

        // 5. Финиш достижим от старта
        Long startNodeId = nodes.stream()
                .filter(n -> "START".equals(n.getNodeType()))
                .map(MapNode::getNodeId)
                .findFirst()
                .orElse(null);
        Long finishNodeId = nodes.stream()
                .filter(n -> "FINISH".equals(n.getNodeType()))
                .map(MapNode::getNodeId)
                .findFirst()
                .orElse(null);

        if (startNodeId != null && finishNodeId != null) {
            if (!isReachable(startNodeId, finishNodeId, nodes, edges, Collections.emptySet())) {
                errors.add("Финиш не достижим от старта");
            }
        }

        // 6. Нет недостижимых узлов (кроме черновых)
        // Fallback-узлы достижимы через штрафной переход (penalty_config.fallbackNodeId),
        // а не только по рёбрам графа, поэтому также считаем их и их потомков достижимыми.
        if (startNodeId != null) {
            Set<Long> reachableFromStart = reachableNodes(startNodeId, nodes, edges, Collections.emptySet());
            for (MapNode node : nodes) {
                if (node.getPenaltyConfig() != null && node.getPenaltyConfig().containsKey("fallbackNodeId")) {
                    Object fallbackObj = node.getPenaltyConfig().get("fallbackNodeId");
                    if (fallbackObj != null) {
                        Long fallbackNodeId = Long.valueOf(fallbackObj.toString());
                        if (nodeIds.contains(fallbackNodeId)) {
                            reachableFromStart.addAll(reachableNodes(fallbackNodeId, nodes, edges, Collections.emptySet()));
                        }
                    }
                }
            }
            for (MapNode node : nodes) {
                if (!reachableFromStart.contains(node.getNodeId())) {
                    errors.add("Узел " + node.getNodeId() + " (" + node.getNodeType() + ") недостижим от старта");
                }
            }
        }

        // 7. Проверка резервных путей: после любого сценария блокировки/штрафа финиш должен быть достижим
        // Для каждого узла с penalty_config.fallbackNodeId проверяем путь от резервного до финиша
        for (MapNode node : nodes) {
            if (node.getPenaltyConfig() != null && node.getPenaltyConfig().containsKey("fallbackNodeId")) {
                Object fallbackObj = node.getPenaltyConfig().get("fallbackNodeId");
                if (fallbackObj != null) {
                    Long fallbackNodeId = Long.valueOf(fallbackObj.toString());
                    if (finishNodeId != null && !isReachable(fallbackNodeId, finishNodeId, nodes, edges, Collections.emptySet())) {
                        errors.add("Из резервного узла " + fallbackNodeId + " (для узла " + node.getNodeId() + ") нет пути к финишу");
                    }
                }
            }
        }

        // 8. Проверка с заблокированными рёбрами: f ∈ Reach(s, (V, E \ B))
        // Если есть блокируемые рёбра, проверяем что финиш всё ещё достижим
        Set<Long> blockableEdgeIds = edges.stream()
                .filter(MapEdge::getIsBlockable)
                .map(MapEdge::getEdgeId)
                .collect(Collectors.toSet());
        if (!blockableEdgeIds.isEmpty() && startNodeId != null && finishNodeId != null) {
            // Проверяем достижимость при блокировке каждого блокируемого ребра по отдельности
            for (Long blockableEdgeId : blockableEdgeIds) {
                Set<Long> blocked = new HashSet<>();
                blocked.add(blockableEdgeId);
                if (!isReachable(startNodeId, finishNodeId, nodes, edges, blocked)) {
                    errors.add("После блокировки ребра " + blockableEdgeId + " финиш недостижим от старта");
                }
            }
        }

        boolean valid = errors.isEmpty();
        return new GraphValidationResult(valid, errors);
    }

    private boolean hasCycle(List<MapNode> nodes, List<MapEdge> edges) {
        Map<Long, List<Long>> adj = new HashMap<>();
        for (MapNode node : nodes) {
            adj.put(node.getNodeId(), new ArrayList<>());
        }
        for (MapEdge edge : edges) {
            adj.computeIfAbsent(edge.getFromNodeId(), k -> new ArrayList<>()).add(edge.getToNodeId());
        }

        Set<Long> visited = new HashSet<>();
        Set<Long> recStack = new HashSet<>();

        for (MapNode node : nodes) {
            if (isCyclic(node.getNodeId(), adj, visited, recStack)) {
                return true;
            }
        }
        return false;
    }

    private boolean isCyclic(Long nodeId, Map<Long, List<Long>> adj, Set<Long> visited, Set<Long> recStack) {
        if (recStack.contains(nodeId)) return true;
        if (visited.contains(nodeId)) return false;

        visited.add(nodeId);
        recStack.add(nodeId);

        List<Long> neighbors = adj.getOrDefault(nodeId, Collections.emptyList());
        for (Long neighbor : neighbors) {
            if (isCyclic(neighbor, adj, visited, recStack)) {
                return true;
            }
        }

        recStack.remove(nodeId);
        return false;
    }

    private boolean isReachable(Long from, Long to, List<MapNode> nodes, List<MapEdge> edges, Set<Long> blockedEdgeIds) {
        if (from.equals(to)) return true;

        Map<Long, List<Long>> adj = new HashMap<>();
        for (MapNode node : nodes) {
            adj.put(node.getNodeId(), new ArrayList<>());
        }
        for (MapEdge edge : edges) {
            if (!blockedEdgeIds.contains(edge.getEdgeId())) {
                adj.computeIfAbsent(edge.getFromNodeId(), k -> new ArrayList<>()).add(edge.getToNodeId());
            }
        }

        Set<Long> visited = new HashSet<>();
        Queue<Long> queue = new LinkedList<>();
        queue.add(from);
        visited.add(from);

        while (!queue.isEmpty()) {
            Long current = queue.poll();
            if (current.equals(to)) return true;
            for (Long neighbor : adj.getOrDefault(current, Collections.emptyList())) {
                if (!visited.contains(neighbor)) {
                    visited.add(neighbor);
                    queue.add(neighbor);
                }
            }
        }
        return false;
    }

    private Set<Long> reachableNodes(Long from, List<MapNode> nodes, List<MapEdge> edges, Set<Long> blockedEdgeIds) {
        Map<Long, List<Long>> adj = new HashMap<>();
        for (MapNode node : nodes) {
            adj.put(node.getNodeId(), new ArrayList<>());
        }
        for (MapEdge edge : edges) {
            if (!blockedEdgeIds.contains(edge.getEdgeId())) {
                adj.computeIfAbsent(edge.getFromNodeId(), k -> new ArrayList<>()).add(edge.getToNodeId());
            }
        }

        Set<Long> visited = new HashSet<>();
        Queue<Long> queue = new LinkedList<>();
        queue.add(from);
        visited.add(from);

        while (!queue.isEmpty()) {
            Long current = queue.poll();
            for (Long neighbor : adj.getOrDefault(current, Collections.emptyList())) {
                if (!visited.contains(neighbor)) {
                    visited.add(neighbor);
                    queue.add(neighbor);
                }
            }
        }
        return visited;
    }
}
