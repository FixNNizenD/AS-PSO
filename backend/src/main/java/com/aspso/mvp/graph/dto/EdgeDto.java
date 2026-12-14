package com.aspso.mvp.graph.dto;

public record EdgeDto(Long id, Long fromNodeId, Long toNodeId, Boolean isBlockable) {}
