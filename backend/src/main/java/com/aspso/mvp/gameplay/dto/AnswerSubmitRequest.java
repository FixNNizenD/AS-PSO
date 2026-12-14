package com.aspso.mvp.gameplay.dto;

import java.util.Map;
import java.util.UUID;

public record AnswerSubmitRequest(
        UUID requestId,
        Long nodeId,
        Map<String, Object> answer
) {}
