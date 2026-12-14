package com.aspso.mvp.maps.dto;

import java.util.Map;

public record MapEdgeDto(
        Long id,
        Long fromNodeId,
        Long toNodeId,
        Boolean isBlockable,
        Map<String, Object> conditionConfig
) {}
