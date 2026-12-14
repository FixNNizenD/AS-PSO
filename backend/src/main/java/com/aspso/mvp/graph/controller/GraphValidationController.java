package com.aspso.mvp.graph.controller;

import com.aspso.mvp.graph.dto.GraphValidationRequest;
import com.aspso.mvp.graph.dto.GraphValidationResult;
import com.aspso.mvp.graph.service.GraphValidatorService;
import com.aspso.mvp.common.dto.BaseResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/maps")
public class GraphValidationController {

    private final GraphValidatorService graphValidatorService;

    public GraphValidationController(GraphValidatorService graphValidatorService) {
        this.graphValidatorService = graphValidatorService;
    }

    @PostMapping("/{mapId}/validate")
    public ResponseEntity<BaseResponse<GraphValidationResult>> validate(@PathVariable Long mapId) {
        GraphValidationResult result = graphValidatorService.validate(mapId);
        return ResponseEntity.ok(BaseResponse.ok(result));
    }
}
