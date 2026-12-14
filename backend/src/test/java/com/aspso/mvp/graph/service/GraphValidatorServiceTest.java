package com.aspso.mvp.graph.service;

import com.aspso.mvp.maps.entity.MapNode;
import com.aspso.mvp.maps.entity.MapEdge;
import com.aspso.mvp.maps.repository.MapNodeRepository;
import com.aspso.mvp.maps.repository.MapEdgeRepository;
import com.aspso.mvp.graph.dto.GraphValidationResult;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.*;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@MockitoSettings(strictness = Strictness.LENIENT)
class GraphValidatorServiceTest {

    @Mock
    private MapNodeRepository nodeRepository;

    @Mock
    private MapEdgeRepository edgeRepository;

    @InjectMocks
    private GraphValidatorService validator;

    private static final Long MAP_ID = 1L;

    @Test
    void shouldValidateValidDag() {
        MapNode start = node(1L, "START");
        MapNode mid = node(2L, "MID");
        MapNode finish = node(3L, "FINISH");
        when(nodeRepository.findByMapMapId(MAP_ID)).thenReturn(List.of(start, mid, finish));
        when(edgeRepository.findByMapMapId(MAP_ID)).thenReturn(List.of(
                edge(10L, 1L, 2L, false),
                edge(11L, 2L, 3L, false)
        ));

        GraphValidationResult result = validator.validate(MAP_ID);

        assertTrue(result.valid(), "Valid DAG should pass validation");
        assertTrue(result.errors().isEmpty(), "No errors expected: " + result.errors());
    }

    @Test
    void shouldRejectMissingStart() {
        MapNode mid = node(2L, "MID");
        MapNode finish = node(3L, "FINISH");
        when(nodeRepository.findByMapMapId(MAP_ID)).thenReturn(List.of(mid, finish));
        when(edgeRepository.findByMapMapId(MAP_ID)).thenReturn(List.of(
                edge(11L, 2L, 3L, false)
        ));

        GraphValidationResult result = validator.validate(MAP_ID);

        assertFalse(result.valid());
        assertTrue(result.errors().stream().anyMatch(e -> e.contains("START")), "Should report missing START: " + result.errors());
    }

    @Test
    void shouldRejectMissingFinish() {
        MapNode start = node(1L, "START");
        MapNode mid = node(2L, "MID");
        when(nodeRepository.findByMapMapId(MAP_ID)).thenReturn(List.of(start, mid));
        when(edgeRepository.findByMapMapId(MAP_ID)).thenReturn(List.of(
                edge(10L, 1L, 2L, false)
        ));

        GraphValidationResult result = validator.validate(MAP_ID);

        assertFalse(result.valid());
        assertTrue(result.errors().stream().anyMatch(e -> e.contains("FINISH")), "Should report missing FINISH: " + result.errors());
    }

    @Test
    void shouldRejectMultipleStarts() {
        MapNode start1 = node(1L, "START");
        MapNode start2 = node(2L, "START");
        MapNode finish = node(3L, "FINISH");
        when(nodeRepository.findByMapMapId(MAP_ID)).thenReturn(List.of(start1, start2, finish));
        when(edgeRepository.findByMapMapId(MAP_ID)).thenReturn(List.of(
                edge(10L, 1L, 3L, false),
                edge(11L, 2L, 3L, false)
        ));

        GraphValidationResult result = validator.validate(MAP_ID);

        assertFalse(result.valid());
        assertTrue(result.errors().stream().anyMatch(e -> e.contains("START")), "Should report multiple STARTs: " + result.errors());
    }

    @Test
    void shouldDetectCycle() {
        MapNode start = node(1L, "START");
        MapNode a = node(2L, "MID");
        MapNode b = node(3L, "MID");
        MapNode finish = node(4L, "FINISH");
        when(nodeRepository.findByMapMapId(MAP_ID)).thenReturn(List.of(start, a, b, finish));
        when(edgeRepository.findByMapMapId(MAP_ID)).thenReturn(List.of(
                edge(10L, 1L, 2L, false),
                edge(11L, 2L, 3L, false),
                edge(12L, 3L, 2L, false), // cycle: 2 -> 3 -> 2
                edge(13L, 3L, 4L, false)
        ));

        GraphValidationResult result = validator.validate(MAP_ID);

        assertFalse(result.valid());
        assertTrue(result.errors().stream().anyMatch(e -> e.contains("цикл") || e.contains("cycle")), "Should detect cycle: " + result.errors());
    }

    @Test
    void shouldRejectUnreachableFinish() {
        MapNode start = node(1L, "START");
        MapNode mid = node(2L, "MID");
        MapNode finish = node(3L, "FINISH");
        MapNode unreachable = node(4L, "MID");
        when(nodeRepository.findByMapMapId(MAP_ID)).thenReturn(List.of(start, mid, finish, unreachable));
        when(edgeRepository.findByMapMapId(MAP_ID)).thenReturn(List.of(
                edge(10L, 1L, 2L, false)
                // finish not reachable from start
        ));

        GraphValidationResult result = validator.validate(MAP_ID);

        assertFalse(result.valid());
        assertTrue(result.errors().stream().anyMatch(e -> e.contains("достижим") || e.contains("reach")), "Should report unreachable finish: " + result.errors());
    }

    @Test
    void shouldRejectEdgeToNonexistentNode() {
        MapNode start = node(1L, "START");
        MapNode finish = node(2L, "FINISH");
        when(nodeRepository.findByMapMapId(MAP_ID)).thenReturn(List.of(start, finish));
        when(edgeRepository.findByMapMapId(MAP_ID)).thenReturn(List.of(
                edge(10L, 1L, 99L, false) // edge to nonexistent node 99
        ));

        GraphValidationResult result = validator.validate(MAP_ID);

        assertFalse(result.valid());
    }

    @Test
    void shouldRejectSelfLoop() {
        MapNode start = node(1L, "START");
        MapNode finish = node(2L, "FINISH");
        when(nodeRepository.findByMapMapId(MAP_ID)).thenReturn(List.of(start, finish));
        when(edgeRepository.findByMapMapId(MAP_ID)).thenReturn(List.of(
                edge(10L, 1L, 1L, false) // self-loop
        ));

        GraphValidationResult result = validator.validate(MAP_ID);

        assertFalse(result.valid());
        assertTrue(result.errors().stream().anyMatch(e -> e.contains("само") || e.contains("self")), "Should report self-loop: " + result.errors());
    }

    @Test
    void shouldValidateFallbackNodeReachableToFinish() {
        MapNode start = node(1L, "START");
        MapNode penaltyNode = node(2L, "MID", Map.of("fallbackNodeId", 3L));
        MapNode fallback = node(3L, "MID");
        MapNode finish = node(4L, "FINISH");
        when(nodeRepository.findByMapMapId(MAP_ID)).thenReturn(List.of(start, penaltyNode, fallback, finish));
        when(edgeRepository.findByMapMapId(MAP_ID)).thenReturn(List.of(
                edge(10L, 1L, 2L, false),
                edge(11L, 2L, 4L, false),
                edge(12L, 3L, 4L, false) // fallback -> finish reachable
        ));

        GraphValidationResult result = validator.validate(MAP_ID);

        assertTrue(result.valid(), "Fallback path to finish should make graph valid: " + result.errors());
    }

    @Test
    void shouldRejectFallbackNodeNotReachableToFinish() {
        MapNode start = node(1L, "START");
        MapNode penaltyNode = node(2L, "MID", Map.of("fallbackNodeId", 3L));
        MapNode fallback = node(3L, "MID");
        MapNode finish = node(4L, "FINISH");
        when(nodeRepository.findByMapMapId(MAP_ID)).thenReturn(List.of(start, penaltyNode, fallback, finish));
        when(edgeRepository.findByMapMapId(MAP_ID)).thenReturn(List.of(
                edge(10L, 1L, 2L, false),
                edge(11L, 2L, 4L, false)
                // fallback (3) has no outgoing edges -> not reachable to finish
        ));

        GraphValidationResult result = validator.validate(MAP_ID);

        assertFalse(result.valid());
        assertTrue(result.errors().stream().anyMatch(e -> e.contains("резервного") || e.contains("fallback")), "Should report unreachable fallback: " + result.errors());
    }

    @Test
    void shouldRejectBlockedEdgeMakesFinishUnreachable() {
        MapNode start = node(1L, "START");
        MapNode mid = node(2L, "MID");
        MapNode finish = node(3L, "FINISH");
        when(nodeRepository.findByMapMapId(MAP_ID)).thenReturn(List.of(start, mid, finish));
        when(edgeRepository.findByMapMapId(MAP_ID)).thenReturn(List.of(
                edge(10L, 1L, 2L, true), // blockable
                edge(11L, 2L, 3L, true)  // blockable - blocking this makes finish unreachable
        ));

        GraphValidationResult result = validator.validate(MAP_ID);

        assertFalse(result.valid());
        assertTrue(result.errors().stream().anyMatch(e -> e.contains("блокиров") || e.contains("block")), "Should report unreachable after block: " + result.errors());
    }

    @Test
    void shouldAcceptBlockedEdgeWithAlternatePath() {
        MapNode start = node(1L, "START");
        MapNode mid = node(2L, "MID");
        MapNode alt = node(3L, "MID");
        MapNode finish = node(4L, "FINISH");
        when(nodeRepository.findByMapMapId(MAP_ID)).thenReturn(List.of(start, mid, alt, finish));
        when(edgeRepository.findByMapMapId(MAP_ID)).thenReturn(List.of(
                edge(10L, 1L, 2L, true), // blockable
                edge(11L, 2L, 4L, true), // blockable
                edge(12L, 1L, 3L, false),
                edge(13L, 3L, 4L, false)
                // Blocking 10: still 1->3->4
                // Blocking 11: still 1->2 (dead end) but 1->3->4 works for finish
        ));

        GraphValidationResult result = validator.validate(MAP_ID);

        assertTrue(result.valid(), "Alternate path should make graph valid: " + result.errors());
    }

    @Test
    void shouldRejectEmptyGraph() {
        when(nodeRepository.findByMapMapId(MAP_ID)).thenReturn(List.of());
        when(edgeRepository.findByMapMapId(MAP_ID)).thenReturn(List.of());

        GraphValidationResult result = validator.validate(MAP_ID);

        assertFalse(result.valid());
        assertTrue(result.errors().stream().anyMatch(e -> e.contains("узлов")), "Should report empty graph: " + result.errors());
    }

    // --- Test helpers ---

    private static MapNode node(Long id, String type) {
        MapNode n = new MapNode();
        n.setNodeId(id);
        n.setNodeType(type);
        return n;
    }

    private static MapNode node(Long id, String type, Map<String, Object> penaltyConfig) {
        MapNode n = node(id, type);
        n.setPenaltyConfig(penaltyConfig);
        return n;
    }

    private static MapEdge edge(Long id, Long from, Long to, Boolean blockable) {
        MapEdge e = new MapEdge();
        e.setEdgeId(id);
        e.setFromNodeId(from);
        e.setToNodeId(to);
        e.setIsBlockable(blockable);
        return e;
    }
}
