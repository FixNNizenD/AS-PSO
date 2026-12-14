package com.aspso.mvp.graph.dto;

import java.util.List;

public record GraphValidationResult(boolean valid, List<String> errors) {}
