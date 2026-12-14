package com.aspso.mvp.graph.dto;

import java.util.Map;

public record NodeDto(Long id, String nodeType, Map<String, Object> penaltyConfig) {}
