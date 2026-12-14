package com.aspso.mvp.maps.dto;

import java.util.Map;

public record AddEdgeRequest(Long fromNodeId, Long toNodeId, Boolean isBlockable,
                             Map<String, Object> conditionConfig) {}
