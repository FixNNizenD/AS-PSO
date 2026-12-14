package com.aspso.mvp.graph.dto;

import java.util.List;

public record GraphValidationRequest(List<NodeDto> nodes, List<EdgeDto> edges) {}
