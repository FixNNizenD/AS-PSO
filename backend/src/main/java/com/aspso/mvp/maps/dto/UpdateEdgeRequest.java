package com.aspso.mvp.maps.dto;

import java.util.Map;

public record UpdateEdgeRequest(
        Long fromNodeId,
        Long toNodeId,
        Boolean isBlockable,
        Map<String, Object> conditionConfig
) {}
