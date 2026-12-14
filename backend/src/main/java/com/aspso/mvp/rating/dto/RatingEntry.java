package com.aspso.mvp.rating.dto;

public record RatingEntry(
        Integer place,
        String displayName,
        Boolean isGuest,
        Double compositeRating,
        Integer score,
        Integer errorCount,
        Integer totalAttempts,
        Integer elapsedSec,
        Boolean finished
) {}
