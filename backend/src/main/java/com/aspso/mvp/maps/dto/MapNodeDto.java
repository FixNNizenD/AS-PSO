package com.aspso.mvp.maps.dto;

import java.util.Map;

public record MapNodeDto(
        Long id,
        Integer number,
        String title,
        String nodeType,
        String taskType,
        Map<String, Object> taskConfig,
        Integer difficulty,
        Integer points,
        Map<String, Object> penaltyConfig
) {}
