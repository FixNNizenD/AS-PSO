package com.aspso.mvp.gameplay.dto;

public record AnswerResult(
        Boolean correct,
        Integer pointsEarned,
        Integer newScore,
        String penalty,
        Long newCurrentNodeId,
        String message,
        Boolean finished,
        Boolean routeChoiceNeeded
) {}
