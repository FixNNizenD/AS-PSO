package com.aspso.mvp.sessions.dto;

public record ParticipantDto(
        Long id,
        String displayName,
        Long currentNodeId,
        Integer score,
        Integer errorCount,
        Integer totalAttempts,
        Integer elapsedSec,
        Boolean finished
) {}
