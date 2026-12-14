package com.aspso.mvp.sessions.dto;

import java.time.Instant;
import java.util.Map;

public record SessionDto(
        Long id,
        Long mapId,
        Long teacherId,
        String roomCode,
        Integer durationSec,
        Map<String, Object> weightsConfig,
        String status,
        Instant startedAt,
        Instant endedAt
) {}
