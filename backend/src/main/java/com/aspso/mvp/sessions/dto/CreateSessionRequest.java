package com.aspso.mvp.sessions.dto;

import java.util.Map;

public record CreateSessionRequest(Long mapId, Integer durationSec, Map<String, Object> weightsConfig) {}
