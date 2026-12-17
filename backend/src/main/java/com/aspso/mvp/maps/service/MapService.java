package com.aspso.mvp.maps.service;

import com.aspso.mvp.auth.entity.User;
import com.aspso.mvp.auth.repository.UserRepository;
import com.aspso.mvp.maps.dto.*;
import com.aspso.mvp.maps.entity.MapEdge;
import com.aspso.mvp.maps.entity.MapNode;
import com.aspso.mvp.maps.entity.RouteMap;
import com.aspso.mvp.maps.repository.MapEdgeRepository;
import com.aspso.mvp.maps.repository.MapNodeRepository;
import com.aspso.mvp.maps.repository.RouteMapRepository;
import com.aspso.mvp.gameplay.repository.GameplayStateRepository;
import com.aspso.mvp.sessions.repository.CompetitionSessionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Transactional
public class MapService {

    private final RouteMapRepository routeMapRepository;
    private final MapNodeRepository mapNodeRepository;
    private final MapEdgeRepository mapEdgeRepository;
    private final GameplayStateRepository gameplayStateRepository;
    private final CompetitionSessionRepository competitionSessionRepository;
    private final UserRepository userRepository;

    public MapService(RouteMapRepository routeMapRepository, MapNodeRepository mapNodeRepository,
                      MapEdgeRepository mapEdgeRepository, GameplayStateRepository gameplayStateRepository,
                      CompetitionSessionRepository competitionSessionRepository,
                      UserRepository userRepository) {
        this.routeMapRepository = routeMapRepository;
        this.mapNodeRepository = mapNodeRepository;
        this.mapEdgeRepository = mapEdgeRepository;
        this.gameplayStateRepository = gameplayStateRepository;
        this.competitionSessionRepository = competitionSessionRepository;
        this.userRepository = userRepository;
    }

    public List<RouteMapDto> listMaps(Long authorId) {
        return routeMapRepository.findByAuthorUserId(authorId).stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    public RouteMapDto createMap(Long authorId, CreateMapRequest request) {
        User author = userRepository.findById(authorId)
                .orElseThrow(() -> new IllegalArgumentException("Author not found"));
        RouteMap map = new RouteMap(request.title(), author);
        map = routeMapRepository.save(map);
        return toDto(map);
    }

    public RouteMapDto getMap(Long mapId, Long authorId) {
        RouteMap map = routeMapRepository.findByMapIdAndAuthorUserId(mapId, authorId)
                .orElseThrow(() -> new IllegalArgumentException("Map not found"));
        return toDto(map);
    }

    public RouteMapDto updateMap(Long mapId, Long authorId, UpdateMapRequest request) {
        RouteMap map = routeMapRepository.findByMapIdAndAuthorUserId(mapId, authorId)
                .orElseThrow(() -> new IllegalArgumentException("Map not found"));
        map.setTitle(request.title());
        map = routeMapRepository.save(map);
        return toDto(map);
    }

    @Transactional
    public void deleteMap(Long mapId, Long authorId) {
        RouteMap map = routeMapRepository.findByMapIdAndAuthorUserId(mapId, authorId)
                .orElseThrow(() -> new IllegalArgumentException("Map not found"));
        // Карта, закреплённая за хотя бы одним соревнованием, удалять нельзя:
        // иначе 경쟁ные сессии окажутся с битой ссылкой на несуществующую карту.
        if (competitionSessionRepository.existsByMapId(mapId)) {
            throw new IllegalArgumentException(
                    "Невозможно удалить карту #" + mapId + ": она используется в одном или нескольких соревнованиях. " +
                            "Завершите или удалите соревнования перед удалением карты.");
        }
        // FK без ON DELETE CASCADE (миграция V1), поэтому удаляем рёбра и узлы карты явно,
        // а затем саму карту. Узлы с историей ответов защищены FK node_attempts,
        // но такие узлы могут существовать только при существующих соревнованиях — проверка выше их исключает.
        // Также очищаем игровые состояния, которые ссылаются на узлы этой карты (current_node_id / checkpoint_node_id),
        // иначе удаление узлов нарушит FK gameplay_state_current_node_id_fkey.
        List<Long> nodeIds = mapNodeRepository.findByMapMapId(mapId).stream()
                .map(MapNode::getNodeId)
                .toList();
        if (!nodeIds.isEmpty()) {
            gameplayStateRepository.deleteByNodeIds(nodeIds);
        }
        mapEdgeRepository.deleteByMapMapId(mapId);
        mapNodeRepository.deleteByMapMapId(mapId);
        routeMapRepository.delete(map);
    }

    @Transactional
    public RouteMapDto addNode(Long mapId, Long authorId, AddNodeRequest request) {
        RouteMap map = routeMapRepository.findByMapIdAndAuthorUserId(mapId, authorId)
                .orElseThrow(() -> new IllegalArgumentException("Map not found"));
        MapNode node = new MapNode(map, normalizeTitle(request.title(), request.taskConfig(), request.nodeType()),
                request.nodeType(), request.taskType(), request.taskConfig(),
                request.difficulty(), request.points(), request.penaltyConfig());
        node = mapNodeRepository.save(node);
        return toDto(map);
    }

    @Transactional
    public RouteMapDto addEdge(Long mapId, Long authorId, AddEdgeRequest request) {
        RouteMap map = routeMapRepository.findByMapIdAndAuthorUserId(mapId, authorId)
                .orElseThrow(() -> new IllegalArgumentException("Map not found"));
        MapEdge edge = new MapEdge(map, request.fromNodeId(), request.toNodeId(),
                request.isBlockable(), request.conditionConfig());
        edge = mapEdgeRepository.save(edge);
        return toDto(map);
    }

    @Transactional
    public RouteMapDto updateNode(Long mapId, Long authorId, Long nodeId, UpdateNodeRequest request) {
        RouteMap map = routeMapRepository.findByMapIdAndAuthorUserId(mapId, authorId)
                .orElseThrow(() -> new IllegalArgumentException("Map not found"));
        MapNode node = mapNodeRepository.findById(nodeId)
                .orElseThrow(() -> new IllegalArgumentException("Node not found"));
        if (!node.getMap().getMapId().equals(mapId)) {
            throw new IllegalArgumentException("Node does not belong to this map");
        }
        if (request.title() != null) {
            node.setTitle(normalizeTitle(request.title(), request.taskConfig(), request.nodeType()));
        }
        if (request.nodeType() != null) node.setNodeType(request.nodeType());
        if (request.taskType() != null) node.setTaskType(request.taskType());
        if (request.taskConfig() != null) node.setTaskConfig(request.taskConfig());
        if (request.difficulty() != null) node.setDifficulty(request.difficulty());
        if (request.points() != null) node.setPoints(request.points());
        if (request.penaltyConfig() != null) node.setPenaltyConfig(request.penaltyConfig());
        mapNodeRepository.save(node);
        return toDto(map);
    }

    @Transactional
    public RouteMapDto updateEdge(Long mapId, Long authorId, Long edgeId, UpdateEdgeRequest request) {
        RouteMap map = routeMapRepository.findByMapIdAndAuthorUserId(mapId, authorId)
                .orElseThrow(() -> new IllegalArgumentException("Map not found"));
        MapEdge edge = mapEdgeRepository.findById(edgeId)
                .orElseThrow(() -> new IllegalArgumentException("Edge not found"));
        if (!edge.getMap().getMapId().equals(mapId)) {
            throw new IllegalArgumentException("Edge does not belong to this map");
        }
        if (request.fromNodeId() != null) edge.setFromNodeId(request.fromNodeId());
        if (request.toNodeId() != null) edge.setToNodeId(request.toNodeId());
        if (request.isBlockable() != null) edge.setIsBlockable(request.isBlockable());
        if (request.conditionConfig() != null) edge.setConditionConfig(request.conditionConfig());
        mapEdgeRepository.save(edge);
        return toDto(map);
    }

    public void deleteNode(Long mapId, Long authorId, Long nodeId) {
        // Проверка принадлежности карты автору (как в остальных операциях).
        routeMapRepository.findByMapIdAndAuthorUserId(mapId, authorId)
                .orElseThrow(() -> new IllegalArgumentException("Map not found"));
        // map_edges ссылается на map_nodes без ON DELETE CASCADE (FK из V1),
        // поэтому связанные рёбра удаляем явно вместе с узлом, иначе БД вернёт 500.
        // Узлы с историей ответов (node_attempts/session_participants) по-прежнему
        // защищены FK: их удаление завершится ошибкой, которую покажет UI.
        mapEdgeRepository.deleteByFromNodeId(nodeId);
        mapEdgeRepository.deleteByToNodeId(nodeId);
        mapNodeRepository.deleteById(nodeId);
    }

    public void deleteEdge(Long mapId, Long authorId, Long edgeId) {
        RouteMap map = routeMapRepository.findByMapIdAndAuthorUserId(mapId, authorId)
                .orElseThrow(() -> new IllegalArgumentException("Map not found"));
        mapEdgeRepository.deleteById(edgeId);
    }

    private RouteMapDto toDto(RouteMap map) {
        List<MapNode> sortedNodes = mapNodeRepository.findByMapMapId(map.getMapId()).stream()
                .sorted(Comparator.comparing(MapNode::getNodeId, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
        List<MapNodeDto> nodes = new java.util.ArrayList<>();
        for (int i = 0; i < sortedNodes.size(); i++) {
            MapNode n = sortedNodes.get(i);
            nodes.add(new MapNodeDto(
                    n.getNodeId(), i + 1, displayTitle(n), n.getNodeType(), n.getTaskType(), n.getTaskConfig(),
                    n.getDifficulty(), n.getPoints(), n.getPenaltyConfig()
            ));
        }

        List<MapEdgeDto> edges = mapEdgeRepository.findByMapMapId(map.getMapId()).stream()
                .map(e -> new MapEdgeDto(
                        e.getEdgeId(), e.getFromNodeId(), e.getToNodeId(),
                        e.getIsBlockable(), e.getConditionConfig()
                ))
                .collect(Collectors.toList());

        return new RouteMapDto(map.getMapId(), map.getTitle(), map.getIsValid(), nodes, edges);
    }

    private String normalizeTitle(String title, Map<String, Object> taskConfig, String nodeType) {
        if (title != null && !title.isBlank()) return title.trim();
        if (taskConfig != null && taskConfig.get("question") != null) {
            String question = String.valueOf(taskConfig.get("question")).trim();
            if (!question.isBlank()) return question;
        }
        return nodeType != null && !nodeType.isBlank() ? nodeType : "Узел";
    }

    private String displayTitle(MapNode node) {
        if (node.getTitle() != null && !node.getTitle().isBlank()) return node.getTitle().trim();
        if (node.getTaskConfig() != null && node.getTaskConfig().get("question") != null) {
            String question = String.valueOf(node.getTaskConfig().get("question")).trim();
            if (!question.isBlank()) return question;
        }
        return node.getNodeType();
    }
}
