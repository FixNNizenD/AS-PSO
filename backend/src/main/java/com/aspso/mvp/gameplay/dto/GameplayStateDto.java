package com.aspso.mvp.gameplay.dto;

import java.util.List;

public record GameplayStateDto(
        Long participantId,
        Long sessionId,
        Long currentNodeId,
        Long checkpointNodeId,
        Integer score,
        Integer errorCount,
        Integer totalAttempts,
        Integer correctAttempts,
        Boolean finished,
        String taskType,
        String question,
        List<String> options,
        String appliedPenalty,
        Boolean awaitingRouteChoice,
        String sessionStatus,
        List<MapNodeInfo> routeOptions,
        List<MapNodeInfo> mapNodes,
        List<MapEdgeInfo> mapEdges
) {}
