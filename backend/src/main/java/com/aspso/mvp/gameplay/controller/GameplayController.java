package com.aspso.mvp.gameplay.controller;

import com.aspso.mvp.gameplay.dto.AnswerResult;
import com.aspso.mvp.gameplay.dto.AnswerSubmitRequest;
import com.aspso.mvp.gameplay.dto.ChooseRouteRequest;
import com.aspso.mvp.gameplay.dto.GameplayStateDto;
import com.aspso.mvp.gameplay.service.GameplayService;
import com.aspso.mvp.common.dto.BaseResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/gameplay")
public class GameplayController {

    private final GameplayService gameplayService;

    public GameplayController(GameplayService gameplayService) {
        this.gameplayService = gameplayService;
    }

    @PostMapping("/answer")
    public ResponseEntity<BaseResponse<AnswerResult>> submitAnswer(
            @RequestHeader("X-Guest-Token") String guestToken,
            @RequestBody AnswerSubmitRequest request) {
        AnswerResult result = gameplayService.submitAnswer(guestToken, request);
        return ResponseEntity.ok(BaseResponse.ok(result));
    }

    @PostMapping("/choose-route")
    public ResponseEntity<BaseResponse<Void>> chooseRoute(
            @RequestHeader("X-Guest-Token") String guestToken,
            @RequestBody ChooseRouteRequest request) {
        gameplayService.chooseRoute(guestToken, request.nodeId());
        return ResponseEntity.ok(BaseResponse.ok(null));
    }

    @GetMapping("/state")
    public ResponseEntity<BaseResponse<GameplayStateDto>> getState(
            @RequestHeader("X-Guest-Token") String guestToken) {
        GameplayStateDto state = gameplayService.getState(guestToken);
        return ResponseEntity.ok(BaseResponse.ok(state));
    }

    @PostMapping("/initialize")
    public ResponseEntity<BaseResponse<Void>> initialize(
            @RequestHeader("X-Guest-Token") String guestToken,
            @RequestParam(required = false) Long startNodeId) {
        gameplayService.initializeGameplayState(guestToken, startNodeId);
        return ResponseEntity.ok(BaseResponse.ok(null));
    }
}
