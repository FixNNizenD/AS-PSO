package com.aspso.mvp.maps.dto;

import java.util.List;

public record RouteMapDto(
        Long id,
        String title,
        Boolean isValid,
        List<MapNodeDto> nodes,
        List<MapEdgeDto> edges
) {}
