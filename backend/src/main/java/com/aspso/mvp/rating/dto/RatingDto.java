package com.aspso.mvp.rating.dto;

import java.util.List;
import java.util.Map;

public record RatingDto(
        Long sessionId,
        List<RatingEntry> entries,
        Map<String, Object> weights
) {}
