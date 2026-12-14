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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Transactional
public class MapService {

    private final RouteMapRepository routeMapRepository;
    private final MapNodeRepository mapNodeRepository;
    private final MapEdgeRepository mapEdgeRepository;
    private final UserRepository userRepository;

    public MapService(RouteMapRepository routeMapRepository, MapNodeRepository mapNodeRepository,
                      MapEdgeRepository mapEdgeRepository, UserRepository userRepository) {
        this.routeMapRepository = routeMapRepository;
        this.mapNodeRepository = mapNodeRepository;
        this.mapEdgeRepository = mapEdgeRepository;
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

    public void deleteMap(Long mapId, Long authorId) {
        RouteMap map = routeMapRepository.findByMapIdAndAuthorUserId(mapId, authorId)
                .orElseThrow(() -> new IllegalArgumentException("Map not found"));
        routeMapRepository.delete(map);
    }

    @Transactional
    public RouteMapDto addNode(Long mapId, Long authorId, AddNodeRequest request) {
        RouteMap map = routeMapRepository.findByMapIdAndAuthorUserId(mapId, authorId)
                .orElseThrow(() -> new IllegalArgumentException("Map not found"));
        MapNode node = new MapNode(map, request.nodeType(), request.taskType(), request.taskConfig(),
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
        List<MapNodeDto> nodes = mapNodeRepository.findByMapMapId(map.getMapId()).stream()
                .map(n -> new MapNodeDto(
                        n.getNodeId(), n.getNodeType(), n.getTaskType(), n.getTaskConfig(),
                        n.getDifficulty(), n.getPoints(), n.getPenaltyConfig()
                ))
                .collect(Collectors.toList());

        List<MapEdgeDto> edges = mapEdgeRepository.findByMapMapId(map.getMapId()).stream()
                .map(e -> new MapEdgeDto(
                        e.getEdgeId(), e.getFromNodeId(), e.getToNodeId(),
                        e.getIsBlockable(), e.getConditionConfig()
                ))
                .collect(Collectors.toList());

        return new RouteMapDto(map.getMapId(), map.getTitle(), map.getIsValid(), nodes, edges);
    }
}
