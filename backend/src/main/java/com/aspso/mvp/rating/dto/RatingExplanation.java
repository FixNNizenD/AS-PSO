package com.aspso.mvp.rating.dto;

import java.util.Map;

public record RatingExplanation(
        String formula,
        Map<String, Object> components,
        Map<String, Double> weights
) {}
