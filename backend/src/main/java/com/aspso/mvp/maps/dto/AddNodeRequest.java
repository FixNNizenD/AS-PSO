package com.aspso.mvp.maps.dto;

import java.util.Map;

public record AddNodeRequest(String nodeType, String taskType, Map<String, Object> taskConfig,
                             Integer difficulty, Integer points, Map<String, Object> penaltyConfig) {}
